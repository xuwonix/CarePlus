package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

@Keep
@IgnoreExtraProperties
data class Specialist(
    @DocumentId val id: String = "",
    val name: String = "",
    val title: String = "",
    val specialty: String = "",
    val experienceYears: Int = 0,
    val rating: Double = 0.0,
    val reviewCount: Int = 0,
    val clinicHospital: String = "",
    val hospitalId: String = "",
    val address: String = "",
    val fee: Double = 0.0,
    val nextAvailableSlot: String = "",
    val bio: String = "",
    val qualifications: String = "",
    val languages: List<String> = listOf("English"),
    val offersVideoConsult: Boolean = true,
    val availableDays: List<String> = emptyList(),
    val timeSlots: List<String> = listOf("09:00 AM", "10:30 AM", "02:00 PM", "04:30 PM", "06:00 PM"),
    val latitude: Double = 0.0,
    val longitude: Double = 0.0
)
