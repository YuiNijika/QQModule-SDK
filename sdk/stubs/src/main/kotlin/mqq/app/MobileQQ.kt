package mqq.app

/** Compile-only stub of the host runtime holder. Not shipped at runtime. */
public open class MobileQQ {
    public open fun peekAppRuntime(): Any? = null

    public companion object {
        @JvmStatic
        public fun getMobileQQ(): MobileQQ = MobileQQ()
    }
}
