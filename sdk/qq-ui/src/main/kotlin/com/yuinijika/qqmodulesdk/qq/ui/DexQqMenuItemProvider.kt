package com.yuinijika.qqmodulesdk.qq.ui

import android.os.Build
import com.android.dx.Code
import com.android.dx.DexMaker
import com.android.dx.FieldId
import com.android.dx.TypeId
import dalvik.system.InMemoryDexClassLoader
import java.lang.reflect.Constructor
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.nio.ByteBuffer

/** Generates a concrete subclass of the host abstract message menu item at runtime. */
internal class DexQqMenuItemProvider private constructor(
    private val messageType: Class<*>,
    private val constructor: Constructor<*>,
) : QqMenuItemProvider {
    override fun create(message: Any, spec: QqMenuItemSpec, click: () -> Unit): Any? {
        if (!messageType.isInstance(message)) return null
        return runCatching {
            constructor.newInstance(message, spec.iconResId, spec.itemId, spec.text, Runnable { click() })
        }.getOrNull()
    }

    companion object {
        private const val AIO_MSG_CLASS = "com.tencent.mobileqq.aio.msg.AIOMsgItem"
        private val ICON_METHOD_NAMES = setOf("b")
        private val ID_METHOD_NAMES = setOf("c")

        fun create(hostClassLoader: ClassLoader, className: String): DexQqMenuItemProvider? {
            if (Build.VERSION.SDK_INT < 26) return null
            val menuClass = runCatching { Class.forName(className, false, hostClassLoader) }.getOrNull() ?: return null
            return runCatching { build(hostClassLoader, className, menuClass) }.getOrNull()
        }

        private fun build(loader: ClassLoader, className: String, menuClass: Class<*>): DexQqMenuItemProvider {
            val abstractMethods = collectAbstractMethods(menuClass)
            require(abstractMethods.size == 5 && abstractMethods.all { it.parameterCount == 0 }) {
                "unexpected abstract method count on ${menuClass.name}"
            }
            val intMethods = abstractMethods.filter { it.returnType == Int::class.javaPrimitiveType }
            val stringMethods = abstractMethods.filter { it.returnType == String::class.java }
            val voidMethods = abstractMethods.filter { it.returnType == Void.TYPE }
            require(intMethods.size == 2 && stringMethods.size == 2 && voidMethods.size == 1) {
                "unexpected abstract method mix on ${menuClass.name}"
            }
            val knownIcon = intMethods.firstOrNull { it.name in ICON_METHOD_NAMES }
            val knownId = intMethods.firstOrNull { it.name in ID_METHOD_NAMES && it !== knownIcon }
            val iconMethod = knownIcon ?: intMethods.firstOrNull { it !== knownId } ?: intMethods.first()
            val idMethod = knownId ?: intMethods.first { it !== iconMethod }
            val superCtor = menuClass.constructors.firstOrNull {
                it.parameterCount == 1 && it.parameterTypes[0].name == AIO_MSG_CLASS
            } ?: menuClass.constructors.firstOrNull { it.parameterCount == 1 }
                ?: error("no single-argument constructor on ${menuClass.name}")
            val msgType = superCtor.parameterTypes[0]

            val dexMaker = DexMaker()
            val generatedName = "Lcom/yuinijika/qqmodulesdk/gen/MenuItem" + Integer.toHexString(className.hashCode()) + ";"
            val generatedType = TypeId.get<Any>(generatedName)
            @Suppress("UNCHECKED_CAST")
            val superType = TypeId.get(menuClass as Class<Any>)
            dexMaker.declare(generatedType, "QqMenuItem.generated", Modifier.PUBLIC, superType)
            val iconField = generatedType.getField(TypeId.INT, "icon")
            val idField = generatedType.getField(TypeId.INT, "id")
            val textField = generatedType.getField(TypeId.STRING, "text")
            val clickField = generatedType.getField(TypeId.get(Runnable::class.java), "click")
            dexMaker.declare(iconField, Modifier.PRIVATE, null)
            dexMaker.declare(idField, Modifier.PRIVATE, null)
            dexMaker.declare(textField, Modifier.PRIVATE, null)
            dexMaker.declare(clickField, Modifier.PRIVATE, null)
            val msgTypeId = TypeId.get(msgType)
            val runnableType = TypeId.get(Runnable::class.java)
            val ctorId = generatedType.getConstructor(msgTypeId, TypeId.INT, TypeId.INT, TypeId.STRING, runnableType)
            val ctorCode = dexMaker.declare(ctorId, Modifier.PUBLIC)
            val thisLocal = ctorCode.getThis(generatedType)
            ctorCode.invokeDirect(superType.getConstructor(msgTypeId), null, thisLocal, ctorCode.getParameter(0, msgTypeId))
            ctorCode.iput(iconField, thisLocal, ctorCode.getParameter(1, TypeId.INT))
            ctorCode.iput(idField, thisLocal, ctorCode.getParameter(2, TypeId.INT))
            ctorCode.iput(textField, thisLocal, ctorCode.getParameter(3, TypeId.STRING))
            ctorCode.iput(clickField, thisLocal, ctorCode.getParameter(4, runnableType))
            ctorCode.returnVoid()
            emitIntGetter(dexMaker, generatedType, iconMethod.name, iconField)
            emitIntGetter(dexMaker, generatedType, idMethod.name, idField)
            for (method in stringMethods) emitStringGetter(dexMaker, generatedType, method.name, textField)
            emitClick(dexMaker, generatedType, voidMethods[0].name, clickField)
            val dexBytes = dexMaker.generate()
            val generatedClassName = generatedName.removePrefix("L").removeSuffix(";").replace("/", ".")
            val generatedLoader = InMemoryDexClassLoader(ByteBuffer.wrap(dexBytes), loader)
            val generatedClass = generatedLoader.loadClass(generatedClassName)
            require(!Modifier.isAbstract(generatedClass.modifiers)) { "generated menu item is still abstract" }
            val ctor = generatedClass.getConstructor(
                msgType,
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
                String::class.java,
                Runnable::class.java,
            )
            return DexQqMenuItemProvider(msgType, ctor)
        }

        private fun collectAbstractMethods(clazz: Class<*>): List<Method> {
            val seen = HashSet<String>()
            val result = ArrayList<Method>()
            var current: Class<*>? = clazz
            while (current != null && current != Any::class.java) {
                for (method in current.declaredMethods) {
                    if (Modifier.isAbstract(method.modifiers) && seen.add(signatureKey(method))) {
                        result += method
                    }
                }
                current = current.superclass
            }
            return result
        }

        private fun signatureKey(method: Method): String {
            val params = method.parameterTypes.joinToString(",") { it.name }
            return method.returnType.name + " " + method.name + "(" + params + ")"
        }

        private fun emitIntGetter(dexMaker: DexMaker, owner: TypeId<Any>, name: String, field: FieldId<Any, Int>) {
            val code = dexMaker.declare(owner.getMethod(TypeId.INT, name), Modifier.PUBLIC)
            val result = code.newLocal(TypeId.INT)
            code.iget(field, result, code.getThis(owner))
            code.returnValue(result)
        }

        private fun emitStringGetter(dexMaker: DexMaker, owner: TypeId<Any>, name: String, field: FieldId<Any, String>) {
            val code = dexMaker.declare(owner.getMethod(TypeId.STRING, name), Modifier.PUBLIC)
            val result = code.newLocal(TypeId.STRING)
            code.iget(field, result, code.getThis(owner))
            code.returnValue(result)
        }

        private fun emitClick(dexMaker: DexMaker, owner: TypeId<Any>, name: String, field: FieldId<Any, Runnable>) {
            val code = dexMaker.declare(owner.getMethod(TypeId.VOID, name), Modifier.PUBLIC)
            val runnable = code.newLocal(TypeId.get(Runnable::class.java))
            code.iget(field, runnable, code.getThis(owner))
            val runMethod = TypeId.get(Runnable::class.java).getMethod(TypeId.VOID, "run")
            code.invokeInterface(runMethod, null, runnable)
            code.returnVoid()
        }
    }
}
