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
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Biotech
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.Appointment
import com.example.data.model.DiagnosticBooking
import com.example.data.model.DiagnosticCenter
import com.example.data.model.DiagnosticTest
import com.example.data.model.HomeCareBooking
import com.example.data.model.HomeCareService
import com.example.data.model.Specialist
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.viewmodel.HealthcareUiState
import com.example.util.MapsNavigationHelper

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PatientBookingTab(
    state: HealthcareUiState,
    onSelectSubTab: (Int) -> Unit,
    onSelectSpecialty: (String) -> Unit,
    onOpenDoctorProfile: (Specialist) -> Unit,
    onBookDoctor: (Specialist) -> Unit,
    onBookTest: (DiagnosticCenter, DiagnosticTest) -> Unit,
    onBookHomeCare: (HomeCareService) -> Unit,
    onRescheduleAppointment: (Appointment) -> Unit,
    onCancelAppointment: (String) -> Unit,
    onRescheduleDiagnostic: (DiagnosticBooking) -> Unit,
    onCancelDiagnostic: (String) -> Unit,
    onRescheduleHomeCare: (HomeCareBooking) -> Unit,
    onCancelHomeCare: (String) -> Unit,
    onOpenChatWithDoctor: (doctorName: String, doctorId: String) -> Unit,
    onLockedChatAttempt: (Specialist) -> Unit
) {
    val strings = LocalAppStrings.current
    val subTabs = listOf(
        "doctors" to strings.bookingTabDoctors,
        "lab_tests" to strings.bookingTabLabs,
        "home_care" to strings.bookingTabHomeCare,
        "my_bookings" to strings.bookingTabMyBookings
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("patient_booking_tab")
    ) {
        SecondaryTabRow(
            selectedTabIndex = state.bookingSubTab.coerceIn(0, subTabs.lastIndex),
            modifier = Modifier.fillMaxWidth()
        ) {
            subTabs.forEachIndexed { index, (tagKey, title) ->
                Tab(
                    selected = state.bookingSubTab == index,
                    onClick = { onSelectSubTab(index) },
                    text = {
                        Text(
                            text = title,
                            maxLines = 1,
                            fontWeight = if (state.bookingSubTab == index) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    modifier = Modifier.testTag("booking_subtab_$tagKey")
                )
            }
        }

        when (state.bookingSubTab) {
            0 -> DoctorsBookingSection(
                specialists = state.specialists,
                bookedSpecialistIds = state.bookedSpecialistIds,
                selectedSpecialty = state.selectedSpecialtyFilter,
                databaseId = state.backendSyncDiagnostics.databaseId,
                deniedCoreCollections = state.backendSyncDiagnostics.corePermissionDenied,
                onSelectSpecialty = onSelectSpecialty,
                onOpenProfile = onOpenDoctorProfile,
                onBook = onBookDoctor,
                onChat = { onOpenChatWithDoctor(it.name, it.id) },
                onLockedChatAttempt = onLockedChatAttempt
            )
            1 -> DiagnosticsBookingSection(
                centers = state.diagnosticCenters,
                databaseId = state.backendSyncDiagnostics.databaseId,
                deniedCoreCollections = state.backendSyncDiagnostics.corePermissionDenied,
                onBookTest = onBookTest
            )
            2 -> HomeCareBookingSection(
                services = state.homeCareServices,
                onBookHomeCare = onBookHomeCare
            )
            else -> MyBookingsSection(
                appointments = state.patientAppointments,
                diagnosticBookings = state.patientDiagnosticBookings,
                homeCareBookings = state.homeCareBookings,
                onRescheduleAppointment = onRescheduleAppointment,
                onCancelAppointment = onCancelAppointment,
                onRescheduleDiagnostic = onRescheduleDiagnostic,
                onCancelDiagnostic = onCancelDiagnostic,
                onRescheduleHomeCare = onRescheduleHomeCare,
                onCancelHomeCare = onCancelHomeCare,
                onOpenChatWithDoctor = onOpenChatWithDoctor,
                onGoToDoctors = { onSelectSubTab(0) }
            )
        }
    }
}

@Composable
private fun DoctorsBookingSection(
    specialists: List<Specialist>,
    bookedSpecialistIds: Set<String>,
    selectedSpecialty: String,
    databaseId: String,
    deniedCoreCollections: List<String>,
    onSelectSpecialty: (String) -> Unit,
    onOpenProfile: (Specialist) -> Unit,
    onBook: (Specialist) -> Unit,
    onChat: (Specialist) -> Unit,
    onLockedChatAttempt: (Specialist) -> Unit
) {
    val strings = LocalAppStrings.current
    val specialties = remember(specialists) {
        val dynamic = specialists.mapNotNull { it.specialty.trim().takeIf { s -> s.isNotBlank() } }.distinct().sorted()
        listOf("All") + dynamic
    }
    var videoOnly by remember { mutableStateOf(false) }
    var sortByFee by remember { mutableStateOf(false) }

    val filtered = remember(specialists, selectedSpecialty, videoOnly, sortByFee) {
        val list = specialists.filter { doc ->
            val matchesSpec = selectedSpecialty == "All" || doc.specialty.equals(selectedSpecialty, ignoreCase = true)
            val matchesVideo = !videoOnly || doc.offersVideoConsult
            matchesSpec && matchesVideo
        }
        if (sortByFee) list.sortedBy { it.fee } else list
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(specialties) { spec ->
                    FilterChip(
                        selected = selectedSpecialty.equals(spec, ignoreCase = true),
                        onClick = { onSelectSpecialty(spec) },
                        label = { Text(spec) },
                        modifier = Modifier.testTag("booking_filter_${spec.lowercase().replace(" ", "_")}")
                    )
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = videoOnly,
                    onClick = { videoOnly = !videoOnly },
                    label = { Text(strings.videoConsult) },
                    leadingIcon = { Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                FilterChip(
                    selected = sortByFee,
                    onClick = { sortByFee = !sortByFee },
                    label = { Text(strings.feeLowToHigh) }
                )
            }
        }

        if (filtered.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.MedicalServices,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = when {
                                specialists.isEmpty() && deniedCoreCollections.isNotEmpty() ->
                                    "Backend access blocked by Firestore rules"
                                specialists.isEmpty() ->
                                    "No doctors listed yet"
                                else ->
                                    "No doctors match your filter"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = when {
                                specialists.isEmpty() && deniedCoreCollections.isNotEmpty() ->
                                    "Permission denied on ${deniedCoreCollections.joinToString(", ")} in database $databaseId. Publish updated firestore.rules in Firebase Console."
                                specialists.isEmpty() ->
                                    "Connected to database ${databaseId.ifBlank { "Firestore" }}. Registered doctors will appear here automatically."
                                else ->
                                    "Try choosing another specialty or clearing active filters."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filtered) { specialist ->
                val isBooked = specialist.id in bookedSpecialistIds
                BookingSpecialistCard(
                    specialist = specialist,
                    isBooked = isBooked,
                    onOpenProfile = { onOpenProfile(specialist) },
                    onBook = { onBook(specialist) },
                    onChat = {
                        if (isBooked) onChat(specialist) else onLockedChatAttempt(specialist)
                    }
                )
            }
        }
    }
}

@Composable
private fun BookingSpecialistCard(
    specialist: Specialist,
    isBooked: Boolean,
    onOpenProfile: () -> Unit,
    onBook: () -> Unit,
    onChat: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder(),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenProfile() }
            .testTag("specialist_card_${specialist.id}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.MedicalServices, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(specialist.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    val subtitle = listOfNotNull(
                        specialist.specialty.takeIf { it.isNotBlank() },
                        if (specialist.experienceYears > 0) "${specialist.experienceYears}y exp" else null
                    ).joinToString(" • ")
                    if (subtitle.isNotBlank()) {
                        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (specialist.rating > 0.0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Star, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(2.dp))
                        Text("${specialist.rating}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (specialist.bio.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(specialist.bio, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val clinicLine = listOfNotNull(
                specialist.clinicHospital.takeIf { it.isNotBlank() },
                specialist.address.takeIf { it.isNotBlank() }
            ).joinToString(" • ")
            if (clinicLine.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = clinicLine,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    TextButton(
                        onClick = { MapsNavigationHelper.openClinicDirections(context, specialist) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("doctor_clinic_directions_${specialist.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Directions,
                            contentDescription = strings.directionsButton,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = strings.directionsButton,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (specialist.nextAvailableSlot.isNotBlank() || specialist.fee > 0.0) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (specialist.nextAvailableSlot.isNotBlank()) {
                        Text("Next: ${specialist.nextAvailableSlot}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }
                    if (specialist.fee > 0.0) {
                        Text("₹${specialist.fee.toInt()} / visit", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onChat,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("message_doctor_button_${specialist.id}")
                ) {
                    Icon(
                        imageVector = if (isBooked) Icons.Default.Chat else Icons.Default.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = if (isBooked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = strings.chatAction,
                        maxLines = 1,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isBooked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = onBook,
                    modifier = Modifier
                        .weight(1.5f)
                        .testTag("book_doctor_button_${specialist.id}")
                ) {
                    Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.bookSlot)
                }
            }
        }
    }
}

@Composable
private fun DiagnosticsBookingSection(
    centers: List<DiagnosticCenter>,
    databaseId: String,
    deniedCoreCollections: List<String>,
    onBookTest: (DiagnosticCenter, DiagnosticTest) -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (centers.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.Biotech,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (deniedCoreCollections.isNotEmpty()) {
                                "Backend access blocked by Firestore rules"
                            } else {
                                "No diagnostic centres listed yet"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (deniedCoreCollections.isNotEmpty()) {
                                "Permission denied on ${deniedCoreCollections.joinToString(", ")} in database $databaseId. Publish updated firestore.rules in Firebase Console."
                            } else {
                                "Connected to database ${databaseId.ifBlank { "Firestore" }}. Registered diagnostic centres and lab tests will appear here automatically."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(centers, key = { center -> "diag_center_${center.id}" }) { center ->
                val matchingTests = center.testsOffered
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(center.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                val centerMeta = listOfNotNull(
                                    center.address.takeIf { it.isNotBlank() },
                                    if (center.distanceKm > 0.0) "${center.distanceKm} km" else null,
                                    center.accreditation.takeIf { it.isNotBlank() },
                                    center.operatingHours.takeIf { it.isNotBlank() }
                                ).joinToString(" • ")
                                if (centerMeta.isNotBlank()) {
                                    Text(centerMeta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (center.providesHomeCollection) {
                                SuggestionChip(onClick = {}, label = { Text("Home Pickup") })
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { MapsNavigationHelper.openDiagnosticCenterDirections(context, center) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("diagnostic_center_directions_${center.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Directions,
                                contentDescription = strings.directionsButton,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = strings.getDirectionsMaps,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        if (matchingTests.isEmpty()) {
                            Text(
                                text = "Lab test catalog updating — get directions or contact this diagnostic centre directly.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            matchingTests.forEach { test ->
                                Card(
                                    shape = RoundedCornerShape(10.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(test.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                            val testMeta = listOfNotNull(
                                                test.sampleType.takeIf { it.isNotBlank() },
                                                test.turnaroundTime.takeIf { it.isNotBlank() }
                                            ).joinToString(" • ")
                                            if (testMeta.isNotBlank()) {
                                                Text(testMeta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            if (test.preparationSummary.isNotBlank()) {
                                                Text("Prep: ${test.preparationSummary}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column(horizontalAlignment = Alignment.End) {
                                            if (test.price > 0.0) {
                                                Text("₹${test.price.toInt()}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                Spacer(modifier = Modifier.height(4.dp))
                                            }
                                            Button(
                                                onClick = { onBookTest(center, test) },
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                                modifier = Modifier.testTag("book_test_${test.id}")
                                            ) {
                                                Text("Book", style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
