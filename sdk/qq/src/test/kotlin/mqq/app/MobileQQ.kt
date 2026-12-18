package mqq.app

class MobileQQ private constructor() {
    private var runtime: Any? = null

    fun peekAppRuntime(): Any? = runtime

    companion object {
        private val instance = MobileQQ()

        @JvmStatic
        fun getMobileQQ(): MobileQQ = instance

        @JvmStatic
        fun setRuntimeForTest(runtime: Any?) {
            instance.runtime = runtime
        }
    }
}
