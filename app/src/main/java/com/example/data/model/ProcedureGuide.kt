package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName

@Keep
@IgnoreExtraProperties
data class ProcedureChecklistStep(
    val stepId: String = "",
    val title: String = "",
    val detail: String = "",
    val timing: String = "",
    @get:PropertyName("isCompleted")
    @PropertyName("isCompleted")
    val isCompleted: Boolean = false
)

@Keep
@IgnoreExtraProperties
data class ProcedureGuide(
    @DocumentId val id: String = "",
    val title: String = "",
    val category: String = "SURGICAL", // SURGICAL, DIAGNOSTIC_IMAGING, ENDOSCOPIC, CARDIOLOGY
    val summary: String = "",
    val estimatedDuration: String = "",
    val anesthesiaType: String = "",
    val recoveryDays: Int = 0,
    val preparationChecklist: List<ProcedureChecklistStep> = emptyList(),
    val procedureOverview: String = "",
    val postCareInstructions: List<String> = emptyList(),
    val warningRedFlags: List<String> = emptyList()
)
