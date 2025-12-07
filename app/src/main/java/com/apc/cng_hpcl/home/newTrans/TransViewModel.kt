package com.apc.cng_hpcl.home.newTrans

import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class TransViewModel @Inject constructor()  : ViewModel() {

    // Image paths and URLs
    val mfmPath = MutableLiveData<String>()
    val mfmUrl = MutableLiveData<String>()
    val presPath = MutableLiveData<String>()
    val presUrl = MutableLiveData<String>()
    val lpPath = MutableLiveData<String>()
    val lpUrl = MutableLiveData<String>()
    val mpPath = MutableLiveData<String>()
    val mpUrl = MutableLiveData<String>()
    val hpPath = MutableLiveData<String>()
    val hpUrl = MutableLiveData<String>()
    val tempPath = MutableLiveData<String>()
    val tempUrl = MutableLiveData<String>()

    // Location data
    var lat = MutableLiveData<String>("")
    var long = MutableLiveData<String>("")
    var stationId = MutableLiveData<String>("")
    var latlng = MutableLiveData<String>("")

    // Pressure values
    var presValue = MutableLiveData<String>("")
    var lpValue = MutableLiveData<String>("")
    var mpValue = MutableLiveData<String>("")
    var hpValue = MutableLiveData<String>("")
    var lmValue = MutableLiveData<String>("0")
    var mmValue = MutableLiveData<String>("0")
    var mfmValue = MutableLiveData<String>("0")
    var hmValue = MutableLiveData<String>("0")
    var tempValue = MutableLiveData<String>("")
    var massValue = MutableLiveData<String>("0")

    // Volume values
    var vol = MutableLiveData<String>("0")
    var volLp = MutableLiveData<String>("0")
    var volMp = MutableLiveData<String>("0")
    var volHp = MutableLiveData<String>("0")

    // Make values
    var tempMake = MutableLiveData<Int>(-1)
    var lpMake = MutableLiveData<Int>(-1)
    var mpMake = MutableLiveData<Int>(-1)
    var hpMake = MutableLiveData<Int>(-1)

    // ✅ NEW: Transaction data - MGS ID, DBS ID, Trans ID
    var mgsId = MutableLiveData<String>("")
    var dbsId = MutableLiveData<String>("")
    var transId = MutableLiveData<String>("")
    var lcvNo = MutableLiveData<String>("")
    var stage = MutableLiveData<Int>(0)

    // ✅ NEW: Method to set transaction data
    fun setTransactionData(
        mgs: String,
        dbs: String,
        trans: String,
        lcv: String,
        stageValue: Int
    ) {
        mgsId.value = mgs
        dbsId.value = dbs
        transId.value = trans
        lcvNo.value = lcv
        stage.value = stageValue
    }

    // ✅ NEW: Clear transaction data after completion
    fun clearTransactionData() {
        mgsId.value = ""
        dbsId.value = ""
        transId.value = ""
        lcvNo.value = ""
        stage.value = 0
    }
}