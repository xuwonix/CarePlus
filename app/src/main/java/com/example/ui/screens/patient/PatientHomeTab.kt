package com.example.ui.screens.patient

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.HealthServiceCategory
import com.example.data.model.NearbyFacility
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.viewmodel.HealthcareUiState
import com.example.ui.viewmodel.MainNavTab

@Composable
fun PatientHomeTab(
    state: HealthcareUiState,
    onNavigateTab: (MainNavTab) -> Unit,
    onNavigateToBooking: (subTab: Int, specialty: String) -> Unit,
    onOpenFacilityDetail: (NearbyFacility) -> Unit,
    onOpenLocationPicker: () -> Unit,
    onOpenChatWithDoctor: (doctorName: String, doctorId: String) -> Unit,
    onOpenInsuranceHub: () -> Unit,
    onQuickEmergencySos: () -> Unit
) {
    val strings = LocalAppStrings.current
    val activeAmbulance = state.patientAmbulanceRequests.firstOrNull { it.status != "COMPLETED" }
    val upcomingAppointments = state.patientAppointments.filter { it.status == "SCHEDULED" }
    val upcomingLabBookings = state.patientDiagnosticBookings.filter {
        it.status == "BOOKED" || it.status == "SAMPLE_COLLECTED"
    }
    val hasUpcoming = upcomingAppointments.isNotEmpty() || upcomingLabBookings.isNotEmpty()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("patient_home_tab"),
        contentPadding = PaddingValues(bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // 1. Greeting & Location Pill Header
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                MaterialTheme.colorScheme.background
                            )
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                val firstName = state.userProfile?.displayName
                    ?.substringBefore(" ")
                    ?.takeIf { it.isNotBlank() }
                    ?: "there"

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${strings.helloPrefix}, $firstName",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = strings.homeSubtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = CardDefaults.outlinedCardBorder(),
                        modifier = Modifier
                            .clickable { onOpenLocationPicker() }
                            .testTag("home_location_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = "Change Location",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = state.selectedLocationArea.substringBefore(",").ifBlank { "Set Location" },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        if (activeAmbulance != null) {
            item {
                ActiveAmbulanceMiniCard(
                    vehicleNumber = activeAmbulance.vehicleNumber,
                    status = activeAmbulance.status,
                    etaMinutes = activeAmbulance.etaMinutes,
                    onViewDetails = { onNavigateTab(MainNavTab.EMERGENCY) }
                )
            }
        }

        // Upcoming Appointments (Doctors & Lab Tests)
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                SectionHeaderRow(
                    title = strings.upcomingAppointments,
                    actionLabel = if (hasUpcoming) strings.viewAll else strings.bookNow,
                    onAction = { onNavigateToBooking(if (hasUpcoming) 3 else 0, "All") }
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (!hasUpcoming) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = CardDefaults.outlinedCardBorder(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clickable { onNavigateToBooking(0, "All") }
                            .testTag("empty_upcoming_appointments_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(strings.noUpcomingVisits, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    text = strings.noUpcomingVisitsSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = strings.bookNow, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(upcomingAppointments, key = { "appt_${it.id}" }) { appt ->
                            UpcomingAppointmentCard(
                                appointment = appt,
                                onChatClick = { onOpenChatWithDoctor(appt.specialistName, appt.specialistId) },
                                onCardClick = { onNavigateToBooking(3, "All") }
                            )
                        }
                        items(upcomingLabBookings, key = { "lab_${it.id}" }) { lab ->
                            UpcomingLabTestCard(
                                booking = lab,
                                onCardClick = { onNavigateToBooking(3, "All") }
                            )
                        }
                    }
                }
            }
        }

        // Health Service Categories
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                SectionTitle(strings.healthServiceCategories)
                Spacer(modifier = Modifier.height(10.dp))
                HealthServiceGrid(
                    categories = HealthServiceCategory.entries,
                    onCategoryClick = { cat ->
                        handleCategoryNavigation(cat, onNavigateTab, onNavigateToBooking, onOpenInsuranceHub, onQuickEmergencySos)
                    }
                )
            }
        }

        // Popular Medical Specialties
        if (state.popularSpecialties.isNotEmpty()) {
            item {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SectionHeaderRow(
                        title = strings.popularSpecialties,
                        actionLabel = strings.seeAll,
                        onAction = { onNavigateToBooking(0, "All") }
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(state.popularSpecialties) { specialty ->
                            SpecialtyTileCard(
                                specialty = specialty,
                                onClick = { onNavigateToBooking(0, specialty.name) }
                            )
                        }
                    }
                }
            }
        }

        // Nearby Hospitals & Diagnostic Centres
        item {
            Column {
                SectionHeaderRow(
                    title = strings.nearbyHospitalsTitle,
                    actionLabel = strings.bookTestAction,
                    onAction = { onNavigateToBooking(1, "All") }
                )
                if (state.selectedLocationArea.isNotBlank()) {
                    Text(
                        text = "${strings.showingFacilitiesNear} ${state.selectedLocationArea}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }
        }

        if (state.nearbyFacilities.isEmpty()) {
            item {
                val deniedCore = state.backendSyncDiagnostics.corePermissionDenied
                val dbId = state.backendSyncDiagnostics.databaseId
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocationOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (deniedCore.isNotEmpty()) {
                                "Backend access blocked by Firestore rules"
                            } else {
                                "No hospitals or clinics listed yet"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (deniedCore.isNotEmpty()) {
                                "Permission denied on ${deniedCore.joinToString(", ")} in database $dbId. Publish updated firestore.rules in Firebase Console."
                            } else {
                                "Connected to database ${dbId.ifBlank { "Firestore" }}. Registered hospitals and diagnostic centres will appear here automatically."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(state.nearbyFacilities, key = { "home_fac_${it.id}" }) { facility ->
                NearbyFacilityCard(
                    facility = facility,
                    onAction = { onOpenFacilityDetail(facility) }
                )
            }
        }
    }
}

private fun handleCategoryNavigation(
    category: HealthServiceCategory,
    onNavigateTab: (MainNavTab) -> Unit,
    onNavigateToBooking: (Int, String) -> Unit,
    onOpenInsuranceHub: () -> Unit,
    onQuickEmergencySos: () -> Unit
) {
    when (category) {
        HealthServiceCategory.SPECIALIST_CONSULT -> onNavigateToBooking(0, "All")
        HealthServiceCategory.LAB_DIAGNOSTICS -> onNavigateToBooking(1, "All")
        HealthServiceCategory.HOME_CARE -> onNavigateToBooking(2, "All")
        HealthServiceCategory.EMERGENCY_EMS -> onQuickEmergencySos()
        HealthServiceCategory.HEALTH_INSURANCE -> onOpenInsuranceHub()
        HealthServiceCategory.PROCEDURE_GUIDES -> onNavigateTab(MainNavTab.RECORDS)
    }
}
