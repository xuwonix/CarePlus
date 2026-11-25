package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName

@Keep
@IgnoreExtraProperties
data class NearbyFacility(
    @DocumentId val id: String = "",
    val name: String = "",
    val facilityType: String = "HOSPITAL", // HOSPITAL, DIAGNOSTIC_CENTER
    val address: String = "",
    val distanceKm: Double = 0.0,
    val rating: Double = 0.0,
    val reviewCount: Int = 0,
    @get:PropertyName("isOpen24x7")
    @PropertyName("isOpen24x7")
    val isOpen24x7: Boolean = false,
    val hasEmergencyUnit: Boolean = false,
    val providesHomeCollection: Boolean = false,
    val departments: List<String> = emptyList(),
    val waitTimeMinutes: Int = 0,
    val phone: String = "",
    val accreditation: String = "",
    val acceptsCashlessInsurance: Boolean = false,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0
)

@Keep
@IgnoreExtraProperties
data class MedicalSpecialtyItem(
    @DocumentId val id: String = "",
    val name: String = "",
    val subtitle: String = "",
    val doctorCount: Int = 0
)

enum class HealthServiceCategory(
    val title: String,
    val subtitle: String
) {
    SPECIALIST_CONSULT("Doctor Visit", "Book specialists"),
    LAB_DIAGNOSTICS("Lab & Scans", "Home collection"),
    HOME_CARE("Home Care", "Nurse & physio"),
    EMERGENCY_EMS("Ambulance", "Rapid 24/7 SOS"),
    HEALTH_INSURANCE("Insurance", "Cashless claims"),
    PROCEDURE_GUIDES("Procedures", "Prep & recovery")
}
