package com.tencent.qqnt.kernel.nativeinterface

interface IOperateCallback {
    fun onResult(resultCode: Int, errMsg: String?)
}
