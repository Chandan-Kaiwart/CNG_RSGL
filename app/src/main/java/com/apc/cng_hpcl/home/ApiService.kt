package com.apc.cng_hpcl.home

import com.google.gson.annotations.SerializedName
import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

// ============================================
// SPINNER ITEM
// ============================================
data class SpinnerItem(
    val displayName: String,
    val hiddenId: String
) {
    override fun toString(): String = displayName
}

// ============================================
// LCV DATA MODELS
// ============================================
data class LcvData(
    @SerializedName("Lcv_Num") val Lcv_Num: String,
    @SerializedName("Cascade_Capacity") val Cascade_Capacity: String,
    @SerializedName("Lcv_Reg_Num") val Lcv_Reg_Num: String? = null,
    @SerializedName("Station_Name") val Station_Name: String? = null
)

data class LcvResponse(
    @SerializedName("success") val success: Boolean,
    @SerializedName("message") val message: String,
    @SerializedName("data") val data: List<LcvData>
)

// ============================================
// TRANSACTION DATA MODELS
// ============================================
data class TransactionData(
    @SerializedName("transaction_id") val transaction_id: String,
    @SerializedName("lcv_id") val lcv_id: String,
    @SerializedName("mgs_station_id") val mgs_station_id: String,
    @SerializedName("gas_transferred") val gas_transferred: String,
    @SerializedName("date_reading") val date_reading: String,
    @SerializedName("status") val status: String? = "pending"
)

data class TransactionResponse(
    @SerializedName("success") val success: Boolean,
    @SerializedName("message") val message: String,
    @SerializedName("data") val data: List<TransactionData>
)

// ============================================
// TRANSACTION DETAILS MODELS
// ============================================
data class TransactionDetailsData(
    @SerializedName("transaction_id") val transaction_id: String,
    @SerializedName("lcv_id") val lcv_id: String,
    @SerializedName("mgs_station_id") val mgs_station_id: String,
    @SerializedName("start_reading") val start_reading: String,
    @SerializedName("close_reading") val close_reading: String,
    @SerializedName("gas_transferred") val gas_transferred: String,
    @SerializedName("rate") val rate: String,
    @SerializedName("date_reading") val date_reading: String
)

data class TransactionDetailsRequest(
    @SerializedName("transaction_id") val transaction_id: String
)

data class TransactionDetailsResponse(
    @SerializedName("success") val success: Boolean,
    @SerializedName("message") val message: String,
    @SerializedName("data") val data: TransactionDetailsData
)

// ============================================
// STATION DATA MODELS
// ============================================
data class StationData(
    @SerializedName("Station_Id") val Station_Id: String,
    @SerializedName("Station_Name") val Station_Name: String,
    @SerializedName("Station_type") val Station_type: String,
    @SerializedName("Station_Address") val Station_Address: String,
    @SerializedName("mgsId") val mgsId: String? = null,
    @SerializedName("rate") val rate: String? = null
)

data class StationResponse(
    @SerializedName("success") val success: Boolean,
    @SerializedName("message") val message: String,
    @SerializedName("data") val data: List<StationData>
)

// ============================================
// CHALLAN DATA MODELS
// ============================================
data class ChallanData(
    @SerializedName("challan_no") val challan_no: String,
    @SerializedName("lcv_id") val lcv_id: String,
    @SerializedName("cascade_capacity") val cascade_capacity: String,
    @SerializedName("station_id") val station_id: String,
    @SerializedName("dbs_station_id_ref") val dbs_station_id_ref: String,
    @SerializedName("lcv_capacity") val lcv_capacity: String,
    @SerializedName("date_reading") val date_reading: String,
    @SerializedName("before_mfm_reading") val before_mfm_reading: String,
    @SerializedName("after_mfm_reading") val after_mfm_reading: String,
    @SerializedName("filled_gas_kg") val filled_gas_kg: String,
    @SerializedName("primary_dbs") val primary_dbs: String,
    @SerializedName("secondary_dbs") val secondary_dbs: String,
    @SerializedName("rate") val rate: String,
    @SerializedName("amount") val amount: String,
    @SerializedName("tax") val tax: String,
    @SerializedName("total_amount") val total_amount: String,
    @SerializedName("transaction_id") val transaction_id: String,

    // MGS Station Details
    @SerializedName("mgs_station_name") val mgs_station_name: String,
    @SerializedName("mgs_station_id") val mgs_station_id: String,
    @SerializedName("mgs_station_type") val mgs_station_type: String,
    @SerializedName("mgs_station_address") val mgs_station_address: String,

    // DBS Station Details
    @SerializedName("dbs_station_name") val dbs_station_name: String,
    @SerializedName("dbs_station_id") val dbs_station_id: String,
    @SerializedName("dbs_station_type") val dbs_station_type: String,
    @SerializedName("dbs_station_address") val dbs_station_address: String
)

data class SaveChallanRequest(
    @SerializedName("apicall") val apicall: String,
    @SerializedName("data") val data: ChallanData
)

// ============================================
// API SERVICE INTERFACE
// ============================================
interface ApiService {

    @GET("API/lcv_api.php?apicall=get_lcv_data")
    fun getLcvData(): Call<LcvResponse>

    @GET("API/transaction_api.php?apicall=get_pending_transactions")
    fun getPendingTransactions(): Call<TransactionResponse>

    @GET("API/station_api.php?apicall=get_station_data")
    fun getStationData(): Call<StationResponse>

    @POST("API/transaction_api.php?apicall=get_transaction_details")
    fun getTransactionDetails(@Body request: TransactionDetailsRequest): Call<TransactionDetailsResponse>

    @POST("API/challan_api.php")
    fun saveChallan(@Body request: SaveChallanRequest): Call<com.google.gson.JsonObject>
}