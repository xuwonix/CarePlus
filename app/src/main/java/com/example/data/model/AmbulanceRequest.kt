package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class AmbulanceRequest(
    @DocumentId val id: String = "",
    val patientId: String = "",
    val patientName: String = "",
    val patientPhone: String = "",
    val pickupAddress: String = "",
    val emergencyType: String = "CARDIAC_OR_RESPIRATORY", // TRAUMA, CARDIAC_OR_RESPIRATORY, MATERNITY, STROKE, GENERAL
    val ambulanceType: String = "ADVANCED_CARDIAC", // BASIC_LIFE_SUPPORT, ADVANCED_CARDIAC, PATIENT_TRANSPORT
    val status: String = "DISPATCHED", // DISPATCHED, EN_ROUTE, ARRIVED, COMPLETED
    val vehicleNumber: String = "Pending Assignment",
    val driverName: String = "108 EMS Dispatch Queue",
    val driverPhone: String = "108",
    val etaMinutes: Long = 0L,
    val hospitalDestination: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
