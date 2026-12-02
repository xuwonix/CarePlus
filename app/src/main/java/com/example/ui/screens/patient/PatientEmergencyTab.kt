package com.example.ui.screens.patient

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Emergency
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.AmbulanceRequest
import com.example.data.model.AmbulanceService
import com.example.data.model.NearbyFacility
import com.example.ui.i18n.LocalAppStrings
import com.example.util.MapsNavigationHelper

@Composable
fun PatientEmergencyTab(
    activeAmbulance: AmbulanceRequest?,
    allRequests: List<AmbulanceRequest>,
    ambulances: List<AmbulanceService>,
    emergencyHospitals: List<NearbyFacility>,
    onTriggerSOS: () -> Unit,
    onDispatchAmbulance: (AmbulanceService) -> Unit,
    onResolveAmbulance: (String) -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("patient_emergency_tab"),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        // 1. Emergency Alert SOS Hero or Active Tracker
        item {
            if (activeAmbulance != null) {
                ActiveAmbulanceFullCard(
                    ambulance = activeAmbulance,
                    onResolve = { onResolveAmbulance(activeAmbulance.id) }
                )
            } else {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.error),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.NotificationsActive,
                                contentDescription = "Emergency Alert SOS",
                                tint = MaterialTheme.colorScheme.onError,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = strings.emergencySosTitle,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = strings.emergencySosDesc,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.88f),
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        Button(
                            onClick = onTriggerSOS,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("emergency_sos_dispatch_button")
                        ) {
                            Icon(imageVector = Icons.Default.Emergency, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = strings.dispatchAmbulanceCta,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }
        }

        // 2. Live Available Ambulances Nearby (Cloud Firestore)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = strings.availableAmbulancesTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = strings.availableAmbulancesSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (ambulances.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("empty_ambulances_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocalShipping,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = strings.noAmbulancesListed,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Connected to live backend directory. Ambulances added in Firestore will appear here automatically. You can still use SOS dispatch above.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(ambulances, key = { "amb_${it.id}" }) { unit ->
                LiveAmbulanceUnitCard(
                    ambulance = unit,
                    callLabel = strings.callAmbulanceCta,
                    dispatchLabel = strings.dispatchUnitCta,
                    onCall = {
                        val dialNumber = unit.driverPhone.ifBlank { "108" }
                        val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$dialNumber"))
                        runCatching { context.startActivity(dialIntent) }
                    },
                    onDispatch = { onDispatchAmbulance(unit) }
                )
            }
        }

        // 3. Ambulance Guide (Plain-English explanation for normal users)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = strings.whichAmbulanceTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                AmbulanceTypeGuideCard(
                    icon = Icons.Default.Favorite,
                    title = "ICU / Cardiac Ambulance (ACLS)",
                    badge = "Critical Emergencies",
                    description = "Like a moving hospital ICU — has ventilator, heart monitor, defibrillator & paramedic. Choose for chest pain, heart attack, stroke, or unconsciousness."
                )
                AmbulanceTypeGuideCard(
                    icon = Icons.Default.MedicalServices,
                    title = "Basic Medical Ambulance (BLS)",
                    badge = "Standard Transport",
                    description = "Equipped with oxygen cylinder, stretcher, first-aid & EMT helper. Choose for fractures, high fever, maternity transport, or non-critical transfers."
                )
            }
        }

        // 4. Nearby 24/7 Emergency Hospitals
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = strings.nearbyEmergencyHospitals,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = strings.nearbyEmergencySubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (emergencyHospitals.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocalHospital,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "No 24/7 emergency hospitals listed yet",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "24/7 emergency facilities synced from the backend will appear here. Use the SOS button above or dial 108 in urgent emergencies.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(emergencyHospitals) { hospital ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.errorContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.LocalHospital,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(hospital.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                val locationLine = listOfNotNull(
                                    if (hospital.distanceKm > 0.0) "${hospital.distanceKm} km" else null,
                                    hospital.address.takeIf { it.isNotBlank() }
                                ).joinToString(" • ")
                                if (locationLine.isNotBlank()) {
                                    Text(locationLine, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                val erLine = listOfNotNull(
                                    if (hospital.waitTimeMinutes > 0) "ER Wait: ~${hospital.waitTimeMinutes} min" else "24/7 Emergency Care",
                                    hospital.phone.takeIf { it.isNotBlank() }
                                ).joinToString(" • ")
                                Text(
                                    text = erLine,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = { MapsNavigationHelper.openFacilityDirections(context, hospital) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("emergency_hospital_directions_${hospital.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Directions,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.getDirectionsMaps, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // 4. Collapsible Critical Emergency First-Aid Protocols (Dropdown Accordions)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Column {
                    Text(
                        text = "Critical Emergency First-Aid Protocols",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Tap any protocol below to expand life-saving steps",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                EmergencyFirstAidDropdownCard(
                    icon = Icons.Default.Favorite,
                    title = "Chest Pain & Cardiac Warning",
                    subtitle = "Heart attack or sudden breathing distress",
                    steps = listOf(
                        "Keep the person seated upright calmly; loosen tight collar or belt.",
                        "If prescribed nitroglycerin is available, assist them in taking it.",
                        "Have them chew 1 regular aspirin (300–325mg) unless allergic.",
                        "If unresponsive and not breathing, start hands-only CPR (100–120 chest pushes/min)."
                    ),
                    testTag = "first_aid_dropdown_cardiac"
                )

                EmergencyFirstAidDropdownCard(
                    icon = Icons.Default.Psychology,
                    title = "Stroke F.A.S.T. Assessment",
                    subtitle = "Sudden numbness, confusion, or slurred speech",
                    steps = listOf(
                        "F — Face: Ask them to smile; check if one side droops.",
                        "A — Arms: Ask them to raise both arms; check if one drifts downward.",
                        "S — Speech: Ask them to repeat a simple phrase; listen for slurring.",
                        "T — Time: Dispatch an ICU/Cardiac ambulance immediately and note the exact time symptoms started."
                    ),
                    testTag = "first_aid_dropdown_stroke"
                )

                EmergencyFirstAidDropdownCard(
                    icon = Icons.Default.Warning,
                    title = "Heavy Bleeding & Road Trauma",
                    subtitle = "Accidents, deep cuts, or suspected fractures",
                    steps = listOf(
                        "Apply firm, steady direct pressure on the wound using a clean cloth or sterile gauze.",
                        "Do not remove a cloth that soaks through—layer another clean cloth directly on top.",
                        "Keep an injured neck, spine, or broken limb completely still; do not force it straight.",
                        "Keep the patient warm and avoid giving food or water before hospital triage."
                    ),
                    testTag = "first_aid_dropdown_trauma"
                )
            }
        }

        if (allRequests.isNotEmpty()) {
            item {
                Text(
                    text = "Recent Emergency Dispatches",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            items(allRequests) { req ->
                val friendlyType = when (req.ambulanceType) {
                    "ADVANCED_CARDIAC" -> "ICU / Cardiac (ACLS)"
                    "BASIC_LIFE_SUPPORT" -> "Basic Medical (BLS)"
                    else -> req.ambulanceType.replace("_", " ")
                }
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text("${req.vehicleNumber} • $friendlyType", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("Pickup: ${req.pickupAddress.ifBlank { "Saved Location" }}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        SuggestionChip(onClick = {}, label = { Text(req.status) })
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveAmbulanceUnitCard(
    ambulance: AmbulanceService,
    callLabel: String,
    dispatchLabel: String,
    onCall: () -> Unit,
    onDispatch: () -> Unit
) {
    val typeLabel = when (ambulance.serviceType) {
        "ADVANCED_CARDIAC" -> "ICU / Cardiac (ACLS)"
        "PATIENT_TRANSPORT" -> "Patient Transport"
        else -> "Basic Medical (BLS)"
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder(),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("live_ambulance_card_${ambulance.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.75f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.LocalShipping,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = ambulance.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (ambulance.available) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            }
                        ) {
                            Text(
                                text = if (ambulance.available) "Available" else "Busy",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (ambulance.available) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    val subtitleParts = listOfNotNull(
                        typeLabel,
                        ambulance.vehicleNumber.takeIf { it.isNotBlank() },
                        ambulance.chargeLabel.takeIf { it.isNotBlank() }
                    )
                    Text(
                        text = subtitleParts.joinToString(" • "),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            val metaParts = listOfNotNull(
                if (ambulance.distanceKm > 0.0) "${ambulance.distanceKm} km away" else null,
                if (ambulance.estimatedResponseMinutes > 0) "ETA ~${ambulance.estimatedResponseMinutes} min" else null,
                ambulance.baseLocation.takeIf { it.isNotBlank() } ?: ambulance.hospitalName.takeIf { it.isNotBlank() }
            )
            if (metaParts.isNotEmpty()) {
                Text(
                    text = metaParts.joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (ambulance.equipmentSummary.isNotBlank()) {
                Text(
                    text = ambulance.equipmentSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (ambulance.driverName.isNotBlank() || ambulance.driverPhone.isNotBlank()) {
                val responderLine = listOfNotNull(
                    ambulance.driverName.takeIf { it.isNotBlank() },
                    ambulance.driverPhone.takeIf { it.isNotBlank() }
                ).joinToString(" • ")
                Text(
                    text = "Responder: $responderLine",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onCall,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("call_ambulance_${ambulance.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Phone,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(callLabel, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = onDispatch,
                    enabled = ambulance.available,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1.2f)
                        .testTag("dispatch_ambulance_${ambulance.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Emergency,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(dispatchLabel, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun AmbulanceTypeGuideCard(
    icon: ImageVector,
    title: String,
    badge: String,
    description: String
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ActiveAmbulanceFullCard(
    ambulance: AmbulanceRequest,
    onResolve: () -> Unit
) {
    val friendlyType = if (ambulance.ambulanceType == "ADVANCED_CARDIAC") {
        "ICU / Cardiac Ambulance (ACLS)"
    } else {
        "Basic Medical Ambulance (BLS)"
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("active_ambulance_card"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        border = CardDefaults.outlinedCardBorder()
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Emergency, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Unit ${ambulance.vehicleNumber}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
                SuggestionChip(onClick = {}, label = { Text(ambulance.status) })
            }

            Text(
                text = friendlyType,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f)
            )

            Spacer(modifier = Modifier.height(12.dp))

            val progress = when (ambulance.status) {
                "DISPATCHED" -> 0.3f
                "EN_ROUTE" -> 0.65f
                "ARRIVED" -> 0.95f
                else -> 1f
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = MaterialTheme.colorScheme.error,
                trackColor = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.2f)
            )

            Spacer(modifier = Modifier.height(14.dp))
            Text("Responder: ${ambulance.driverName} (${ambulance.driverPhone})", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(2.dp))
            Text("Pickup: ${ambulance.pickupAddress}", style = MaterialTheme.typography.bodySmall)
            Text("Destination: ${ambulance.hospitalDestination}", style = MaterialTheme.typography.bodySmall)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (ambulance.etaMinutes > 0L) {
                    "Estimated Arrival: ${ambulance.etaMinutes} minutes"
                } else {
                    "Dispatch Status: Awaiting unit assignment"
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.error
            )
            Spacer(modifier = Modifier.height(14.dp))
            OutlinedButton(
                onClick = onResolve,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Mark Completed / Cancel Alert")
            }
        }
    }
}

@Composable
private fun EmergencyFirstAidDropdownCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    steps: List<String>,
    testTag: String
) {
    var expanded by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder(),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
            .testTag(testTag)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse steps" else "Expand steps",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        steps.forEachIndexed { idx, step ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = "${idx + 1}.",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.width(20.dp)
                                )
                                Text(
                                    text = step,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
