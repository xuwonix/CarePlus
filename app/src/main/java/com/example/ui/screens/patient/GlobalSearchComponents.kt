package com.example.ui.screens.patient

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Biotech
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.DiagnosticCenter
import com.example.data.model.DiagnosticTest
import com.example.data.model.NearbyFacility
import com.example.data.model.ProcedureGuide
import com.example.data.model.Specialist
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.viewmodel.HealthcareUiState
import com.example.ui.viewmodel.MainNavTab
import com.example.util.MapsNavigationHelper

enum class GlobalSearchFilter(val label: String) {
    ALL("All"),
    HOSPITALS("Hospitals"),
    DOCTORS("Doctors"),
    DIAGNOSTIC_LABS("Diagnostic Labs"),
    LAB_TESTS("Lab Tests")
}

private fun matchesQueryTokens(query: String, vararg fields: String): Boolean {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return false
    val combined = fields.filter { it.isNotBlank() }.joinToString(" ").lowercase()
    if (combined.contains(trimmed.lowercase())) return true
    val tokens = trimmed.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
    return tokens.isNotEmpty() && tokens.all { token -> combined.contains(token) }
}

@Composable
fun GlobalTopSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = {
                    Text(
                        text = strings.searchPlaceholder,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Search",
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = { onQueryChange("") },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("global_clear_search_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = "Clear search"
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("global_search_input")
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        }
    }
}

@Composable
fun GlobalSearchResultsPanel(
    state: HealthcareUiState,
    onQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    onOpenDoctorProfile: (Specialist) -> Unit,
    onBookDoctor: (Specialist) -> Unit,
    onOpenChatWithDoctor: (doctorName: String, doctorId: String) -> Unit,
    onLockedChatAttempt: (Specialist) -> Unit,
    onOpenFacilityDetail: (NearbyFacility) -> Unit,
    onBookTest: (DiagnosticCenter, DiagnosticTest) -> Unit,
    onSelectProcedure: (ProcedureGuide) -> Unit,
    onNavigateTab: (MainNavTab) -> Unit
) {
    BackHandler { onClearSearch() }

    val query = state.searchQuery.trim()
    var selectedFilter by rememberSaveable { mutableStateOf(GlobalSearchFilter.ALL) }

    val matchedHospitals = remember(state.nearbyFacilities, query) {
        state.nearbyFacilities.filter { fac ->
            fac.facilityType.equals("HOSPITAL", ignoreCase = true) && matchesQueryTokens(
                query,
                fac.name,
                fac.address,
                fac.departments.joinToString(" "),
                fac.accreditation,
                fac.phone,
                "hospital clinic",
                if (fac.hasEmergencyUnit) "emergency er trauma" else "",
                if (fac.isOpen24x7) "24x7 24/7 open" else ""
            )
        }
    }

    val matchedDoctors = remember(state.specialists, query) {
        state.specialists.filter { doc ->
            matchesQueryTokens(
                query,
                doc.name,
                doc.title,
                doc.specialty,
                doc.clinicHospital,
                doc.qualifications,
                doc.address,
                doc.languages.joinToString(" "),
                doc.bio,
                "doctor specialist dr",
                if (doc.offersVideoConsult) "video teleconsult online" else ""
            )
        }
    }

    val matchedDiagnosticLabs = remember(state.diagnosticCenters, state.nearbyFacilities, query) {
        val fromCenters = state.diagnosticCenters.filter { center ->
            matchesQueryTokens(
                query,
                center.name,
                center.address,
                center.accreditation,
                center.operatingHours,
                center.testsOffered.joinToString(" ") { "${it.name} ${it.category}" },
                "diagnostic lab pathology center scan",
                if (center.providesHomeCollection) "home collection pickup" else ""
            )
        }
        val centerNames = fromCenters.map { it.name.trim().lowercase() }.toSet()
        val extraFromFacilities = state.nearbyFacilities.filter { fac ->
            !fac.facilityType.equals("HOSPITAL", ignoreCase = true) &&
                fac.name.trim().lowercase() !in centerNames &&
                matchesQueryTokens(
                    query,
                    fac.name,
                    fac.address,
                    fac.departments.joinToString(" "),
                    fac.accreditation,
                    "diagnostic lab pathology center"
                )
        }.map { fac ->
            DiagnosticCenter(
                id = fac.id,
                name = fac.name,
                address = fac.address,
                distanceKm = fac.distanceKm,
                rating = fac.rating,
                providesHomeCollection = fac.providesHomeCollection,
                accreditation = fac.accreditation,
                operatingHours = if (fac.isOpen24x7) "24x7" else "",
                latitude = fac.latitude,
                longitude = fac.longitude
            )
        }
        fromCenters + extraFromFacilities
    }

    val matchedLabTests = remember(state.diagnosticCenters, query) {
        state.diagnosticCenters.flatMap { center ->
            center.testsOffered.filter { test ->
                matchesQueryTokens(
                    query,
                    test.name,
                    test.category,
                    test.sampleType,
                    test.preparationSummary,
                    center.name,
                    center.address,
                    "lab test diagnostic blood"
                )
            }.map { test -> center to test }
        }
    }

    val matchedAmbulances = remember(state.ambulances, query) {
        state.ambulances.filter { amb ->
            matchesQueryTokens(
                query,
                amb.name,
                amb.vehicleNumber,
                amb.baseLocation,
                amb.hospitalName,
                amb.serviceType,
                amb.equipmentSummary,
                "ambulance emergency ems 108"
            )
        }
    }

    val matchedGuides = remember(state.procedureGuides, query) {
        state.procedureGuides.filter { guide ->
            matchesQueryTokens(query, guide.title, guide.summary, guide.category)
        }
    }

    val totalCount = matchedHospitals.size + matchedDoctors.size +
        matchedDiagnosticLabs.size + matchedLabTests.size +
        matchedAmbulances.size + matchedGuides.size

    val showHospitals = selectedFilter == GlobalSearchFilter.ALL || selectedFilter == GlobalSearchFilter.HOSPITALS
    val showDoctors = selectedFilter == GlobalSearchFilter.ALL || selectedFilter == GlobalSearchFilter.DOCTORS
    val showLabs = selectedFilter == GlobalSearchFilter.ALL || selectedFilter == GlobalSearchFilter.DIAGNOSTIC_LABS
    val showTests = selectedFilter == GlobalSearchFilter.ALL || selectedFilter == GlobalSearchFilter.LAB_TESTS
    val showExtras = selectedFilter == GlobalSearchFilter.ALL

    val visibleMatchCount = (if (showHospitals) matchedHospitals.size else 0) +
        (if (showDoctors) matchedDoctors.size else 0) +
        (if (showLabs) matchedDiagnosticLabs.size else 0) +
        (if (showTests) matchedLabTests.size else 0) +
        (if (showExtras) matchedAmbulances.size + matchedGuides.size else 0)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("global_search_results_list"),
        contentPadding = PaddingValues(top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Results for \"$query\" ($visibleMatchCount)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = onClearSearch,
                    modifier = Modifier.testTag("global_search_close_button")
                ) {
                    Text("Close")
                }
            }
        }

        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(GlobalSearchFilter.entries) { filter ->
                    val count = when (filter) {
                        GlobalSearchFilter.ALL -> totalCount
                        GlobalSearchFilter.HOSPITALS -> matchedHospitals.size
                        GlobalSearchFilter.DOCTORS -> matchedDoctors.size
                        GlobalSearchFilter.DIAGNOSTIC_LABS -> matchedDiagnosticLabs.size
                        GlobalSearchFilter.LAB_TESTS -> matchedLabTests.size
                    }
                    val icon = when (filter) {
                        GlobalSearchFilter.ALL -> Icons.Default.Search
                        GlobalSearchFilter.HOSPITALS -> Icons.Default.LocalHospital
                        GlobalSearchFilter.DOCTORS -> Icons.Default.MedicalServices
                        GlobalSearchFilter.DIAGNOSTIC_LABS -> Icons.Default.Biotech
                        GlobalSearchFilter.LAB_TESTS -> Icons.Default.Science
                    }
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = { Text("${filter.label} ($count)") },
                        leadingIcon = {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier.testTag("global_search_chip_${filter.name.lowercase()}")
                    )
                }
            }
        }

        if (visibleMatchCount == 0) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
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
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(38.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "No matching ${if (selectedFilter == GlobalSearchFilter.ALL) "results" else selectedFilter.label.lowercase()} for \"$query\"",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Try searching by hospital name, doctor specialty, diagnostic lab, or test name.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf("Hospital", "Diagnostic", "Blood").forEach { suggestion ->
                                SuggestionChip(
                                    onClick = {
                                        selectedFilter = GlobalSearchFilter.ALL
                                        onQueryChange(suggestion)
                                    },
                                    label = { Text(suggestion) }
                                )
                            }
                        }
                    }
                }
            }
        } else {
            if (showHospitals && matchedHospitals.isNotEmpty()) {
                item { SectionTitle("Hospitals (${matchedHospitals.size})") }
                items(matchedHospitals, key = { "gs_hosp_${it.id}" }) { hospital ->
                    NearbyFacilityCard(
                        facility = hospital,
                        onAction = { onOpenFacilityDetail(hospital) }
                    )
                }
            }

            if (showDoctors && matchedDoctors.isNotEmpty()) {
                item { SectionTitle("Doctors (${matchedDoctors.size})") }
                items(matchedDoctors, key = { "gs_doc_${it.id}" }) { doctor ->
                    val isBooked = doctor.id in state.bookedSpecialistIds
                    SearchDoctorResultCard(
                        specialist = doctor,
                        isBooked = isBooked,
                        onOpenProfile = { onOpenDoctorProfile(doctor) },
                        onBook = { onBookDoctor(doctor) },
                        onChat = {
                            if (isBooked) {
                                onOpenChatWithDoctor(doctor.name, doctor.id)
                            } else {
                                onLockedChatAttempt(doctor)
                            }
                        }
                    )
                }
            }

            if (showLabs && matchedDiagnosticLabs.isNotEmpty()) {
                item { SectionTitle("Diagnostic Labs (${matchedDiagnosticLabs.size})") }
                items(matchedDiagnosticLabs, key = { "gs_lab_${it.id}" }) { lab ->
                    SearchDiagnosticLabCard(
                        center = lab,
                        onOpenLab = {
                            val matchingFacility = state.nearbyFacilities.firstOrNull {
                                it.id == lab.id || it.name.equals(lab.name, ignoreCase = true)
                            } ?: NearbyFacility(
                                id = lab.id,
                                name = lab.name,
                                facilityType = "DIAGNOSTIC_CENTER",
                                address = lab.address,
                                distanceKm = lab.distanceKm,
                                rating = lab.rating,
                                isOpen24x7 = lab.operatingHours.contains("24", ignoreCase = true),
                                providesHomeCollection = lab.providesHomeCollection,
                                departments = lab.testsOffered.map { it.name }.take(4),
                                accreditation = lab.accreditation,
                                latitude = lab.latitude,
                                longitude = lab.longitude
                            )
                            onOpenFacilityDetail(matchingFacility)
                        }
                    )
                }
            }

            if (showTests && matchedLabTests.isNotEmpty()) {
                item { SectionTitle("Lab Tests (${matchedLabTests.size})") }
                items(
                    items = matchedLabTests,
                    key = { (center, test) -> "gs_test_${center.id}_${test.id}_${test.name}" }
                ) { (center, test) ->
                    SearchTestResultCard(
                        center = center,
                        test = test,
                        onBook = { onBookTest(center, test) }
                    )
                }
            }

            if (showExtras && matchedAmbulances.isNotEmpty()) {
                item { SectionTitle("Ambulances (${matchedAmbulances.size})") }
                items(matchedAmbulances, key = { "gs_amb_${it.id}" }) { amb ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = CardDefaults.outlinedCardBorder(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clickable {
                                onClearSearch()
                                onNavigateTab(MainNavTab.EMERGENCY)
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.LocalShipping, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(amb.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                val sub = listOfNotNull(
                                    amb.vehicleNumber.takeIf { it.isNotBlank() },
                                    amb.baseLocation.takeIf { it.isNotBlank() } ?: amb.hospitalName.takeIf { it.isNotBlank() },
                                    amb.driverPhone.takeIf { it.isNotBlank() }
                                ).joinToString(" • ")
                                if (sub.isNotBlank()) {
                                    Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }

            if (showExtras && matchedGuides.isNotEmpty()) {
                item { SectionTitle("Procedure Guides (${matchedGuides.size})") }
                items(matchedGuides, key = { "gs_guide_${it.id}" }) { guide ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = CardDefaults.outlinedCardBorder(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clickable { onSelectProcedure(guide) }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(guide.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(guide.summary, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchDiagnosticLabCard(
    center: DiagnosticCenter,
    onOpenLab: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder(),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clickable { onOpenLab() }
            .testTag("search_diagnostic_lab_${center.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Biotech,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = center.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        val locationSummary = listOfNotNull(
                            if (center.distanceKm > 0.0) "${center.distanceKm} km" else null,
                            center.address.takeIf { it.isNotBlank() },
                            center.accreditation.takeIf { it.isNotBlank() }
                        ).joinToString(" • ")
                        if (locationSummary.isNotBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.LocationOn,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                                Text(
                                    text = locationSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                if (center.rating > 0.0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = "${center.rating}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (center.providesHomeCollection) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "Home Sample Pickup",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                val testsCountLabel = if (center.testsOffered.isNotEmpty()) {
                    "${center.testsOffered.size} lab test${if (center.testsOffered.size == 1) "" else "s"} available"
                } else {
                    center.operatingHours.ifBlank { "Diagnostic Lab" }
                }
                Text(
                    text = testsCountLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { MapsNavigationHelper.openDiagnosticCenterDirections(context, center) },
                    modifier = Modifier.weight(0.95f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Directions,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = strings.directionsButton,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Button(
                    onClick = onOpenLab,
                    modifier = Modifier.weight(1.35f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = strings.viewLabTests,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
