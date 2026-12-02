package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.model.AmbulanceRequest
import com.example.data.model.AmbulanceService
import com.example.data.model.AppNotification
import com.example.data.model.Appointment
import com.example.data.model.ChatMessage
import com.example.data.model.DiagnosticBooking
import com.example.data.model.DiagnosticCenter
import com.example.data.model.DiagnosticTest
import com.example.data.model.FamilyMember
import com.example.data.model.HomeCareBooking
import com.example.data.model.HomeCareService
import com.example.data.model.InsuranceClaim
import com.example.data.model.InsurancePartner
import com.example.data.model.MedicalRecord
import com.example.data.model.MedicalSpecialtyItem
import com.example.data.model.NearbyFacility
import com.example.data.model.PaymentRecord
import com.example.data.model.ProcedureGuide
import com.example.data.model.Review
import com.example.data.model.Specialist
import com.example.data.model.SupportTicket
import com.example.data.model.UserInsurancePolicy
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.tasks.await

data class BackendSyncDiagnostics(
    val databaseId: String = "",
    val collectionCounts: Map<String, Int> = emptyMap(),
    val permissionDeniedCollections: Set<String> = emptySet(),
    val errorMessages: Map<String, String> = emptyMap()
) {
    val totalSyncedCatalogItems: Int
        get() = collectionCounts.values.sum()

    val corePermissionDenied: List<String>
        get() {
            val coreKeys = setOf(
                "hospitals", "facilities", "registered_hospitals", "hospital_registrations", "providers",
                "diagnostic_centers", "diagnosticCenters", "diagnostic_centres", "diagnostic_labs", "diagnosticLabs", "labs",
                "lab_tests", "labTests", "diagnostic_tests", "diagnosticTests", "tests",
                "doctors", "specialists", "ambulances"
            )
            return permissionDeniedCollections.filter { it in coreKeys }.sorted()
        }
}

class HealthcareRepository(
    private val db: FirebaseFirestore,
    val databaseId: String = ""
) {

    companion object {
        const val SUPPORT_DESK_CONSULTATION_ID = "support_care_desk"
        const val SUPPORT_DESK_RECIPIENT_ID = "support_care_desk"
        const val SUPPORT_DESK_RECIPIENT_NAME = "Nidanmitra Care Coordinator"
        const val INSURANCE_DESK_CONSULTATION_ID = "insurance_assistance_desk"
        const val INSURANCE_DESK_RECIPIENT_ID = "insurance_assistance_desk"
        const val INSURANCE_DESK_RECIPIENT_NAME = "Nidanmitra Insurance Assistance"
    }

    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        databaseId = context.applicationContext.getString(R.string.firestore_database_id)
    )

    private val auth = Firebase.auth

    private val _syncDiagnostics = MutableStateFlow(BackendSyncDiagnostics(databaseId = databaseId))
    val syncDiagnostics: StateFlow<BackendSyncDiagnostics> = _syncDiagnostics.asStateFlow()

    private fun recordCollectionSuccess(label: String, count: Int) {
        _syncDiagnostics.update { current ->
            current.copy(
                collectionCounts = current.collectionCounts + (label to count),
                permissionDeniedCollections = current.permissionDeniedCollections - label,
                errorMessages = current.errorMessages - label
            )
        }
    }

    private fun recordCollectionError(label: String, error: Throwable) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError != null) {
            _syncDiagnostics.update { current ->
                val updatedDenied = if (firestoreError.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    current.permissionDeniedCollections + label
                } else {
                    current.permissionDeniedCollections
                }
                current.copy(
                    permissionDeniedCollections = updatedDenied,
                    errorMessages = current.errorMessages + (label to "${firestoreError.code}: ${firestoreError.message.orEmpty()}")
                )
            }
        }
    }

    private fun <T> QuerySnapshot.toEstimatedObjects(clazz: Class<T>): List<T> {
        return documents.mapNotNull { doc ->
            try {
                doc.toObject(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } catch (e: Exception) {
                Log.w("HealthcareRepo", "Skipped malformed doc ${doc.id}: ${e.message}")
                null
            }
        }
    }

    private fun handleStreamError(error: Throwable, label: String): FirebaseFirestoreException? {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError != null) {
            Log.w("HealthcareRepo", "Firestore stream error ($label) [${firestoreError.code}]: ${firestoreError.message}")
            return firestoreError
        } else if (error is CancellationException) {
            throw error
        } else {
            Log.w("HealthcareRepo", "Error observing $label: ${error.message}")
            return null
        }
    }

    private fun <T> observeFilteredQueryFallback(
        collectionName: String,
        mapper: (DocumentSnapshot) -> T?
    ): Flow<List<T>> {
        val col = db.collection(collectionName)
        val filteredQueries: List<Pair<String, Query>> = listOf(
            "status=APPROVED" to col.whereEqualTo("status", "APPROVED"),
            "status=approved" to col.whereEqualTo("status", "approved"),
            "status=ACTIVE" to col.whereEqualTo("status", "ACTIVE"),
            "status=active" to col.whereEqualTo("status", "active"),
            "verified=true" to col.whereEqualTo("verified", true),
            "isApproved=true" to col.whereEqualTo("isApproved", true),
            "isActive=true" to col.whereEqualTo("isActive", true)
        )
        val flows = filteredQueries.map { (tag, query) ->
            query.snapshots()
                .map { snap ->
                    val mapped = snap.mapDocumentsSafely("$collectionName($tag)", mapper)
                    if (mapped.isNotEmpty() || snap.documents.isNotEmpty()) {
                        recordCollectionSuccess(collectionName, snap.documents.size)
                    }
                    mapped
                }
                .catch { emit(emptyList()) }
                .onStart { emit(emptyList()) }
        }
        return combine(flows) { arrays ->
            arrays.flatMap { it }
        }
    }

    private fun <T> observeCatalogCollection(
        collectionName: String,
        mapper: (DocumentSnapshot) -> T?
    ): Flow<List<T>> = db.collection(collectionName)
        .snapshots()
        .map { snap ->
            recordCollectionSuccess(collectionName, snap.documents.size)
            snap.mapDocumentsSafely(collectionName, mapper)
        }
        .catch { error ->
            val fsError = handleStreamError(error, collectionName)
            recordCollectionError(collectionName, error)
            if (fsError?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                emitAll(observeFilteredQueryFallback(collectionName, mapper))
            } else {
                emit(emptyList())
            }
        }
        .onStart { emit(emptyList()) }

    private fun <T> observeCatalogCollectionGroup(
        groupName: String,
        mapper: (DocumentSnapshot) -> T?
    ): Flow<List<T>> = db.collectionGroup(groupName)
        .snapshots()
        .map { snap ->
            recordCollectionSuccess("group:$groupName", snap.documents.size)
            snap.mapDocumentsSafely("group:$groupName", mapper)
        }
        .catch { error ->
            handleStreamError(error, "group:$groupName")
            emit(emptyList())
        }
        .onStart { emit(emptyList()) }

    private fun mergeFacilities(lists: List<Pair<String, List<NearbyFacility>>>): List<NearbyFacility> {
        val byKey = LinkedHashMap<String, NearbyFacility>()
        val usedIds = mutableSetOf<String>()
        for ((source, items) in lists) {
            for (fac in items) {
                val normalizedName = fac.name.trim().lowercase()
                val existingById = byKey.values.firstOrNull { it.id == fac.id && it.name.trim().lowercase() == normalizedName }
                val existingByName = byKey[normalizedName]
                val existing = existingById ?: existingByName
                if (existing != null) {
                    val merged = existing.copy(
                        address = existing.address.ifBlank { fac.address },
                        distanceKm = if (existing.distanceKm > 0.0) existing.distanceKm else fac.distanceKm,
                        rating = if (existing.rating > 0.0) existing.rating else fac.rating,
                        reviewCount = maxOf(existing.reviewCount, fac.reviewCount),
                        isOpen24x7 = existing.isOpen24x7 || fac.isOpen24x7,
                        hasEmergencyUnit = existing.hasEmergencyUnit || fac.hasEmergencyUnit,
                        providesHomeCollection = existing.providesHomeCollection || fac.providesHomeCollection,
                        departments = (existing.departments + fac.departments).distinct(),
                        waitTimeMinutes = if (existing.waitTimeMinutes > 0) existing.waitTimeMinutes else fac.waitTimeMinutes,
                        phone = existing.phone.ifBlank { fac.phone },
                        accreditation = existing.accreditation.ifBlank { fac.accreditation },
                        acceptsCashlessInsurance = existing.acceptsCashlessInsurance || fac.acceptsCashlessInsurance,
                        latitude = if (existing.latitude != 0.0) existing.latitude else fac.latitude,
                        longitude = if (existing.longitude != 0.0) existing.longitude else fac.longitude
                    )
                    byKey[existing.name.trim().lowercase()] = merged
                } else {
                    val safeId = if (fac.id in usedIds) "${source}_${fac.id}" else fac.id
                    usedIds.add(safeId)
                    byKey[normalizedName] = fac.copy(id = safeId)
                }
            }
        }
        return byKey.values.toList()
    }

    private fun mergeDiagnosticCentersAndTests(
        centerLists: List<Pair<String, List<DiagnosticCenter>>>,
        facilityLookup: List<NearbyFacility>,
        linkedTests: List<BackendLinkedLabTest>
    ): List<DiagnosticCenter> {
        val centersByKey = LinkedHashMap<String, DiagnosticCenter>()
        val usedIds = mutableSetOf<String>()

        fun upsertCenter(source: String, center: DiagnosticCenter) {
            val normalizedName = center.name.trim().lowercase()
            val existing = centersByKey.values.firstOrNull {
                it.id == center.id || it.name.trim().lowercase() == normalizedName
            }
            if (existing != null) {
                val mergedTests = (existing.testsOffered + center.testsOffered)
                    .distinctBy { it.name.trim().lowercase() }
                val updated = existing.copy(
                    address = existing.address.ifBlank { center.address },
                    distanceKm = if (existing.distanceKm > 0.0) existing.distanceKm else center.distanceKm,
                    rating = if (existing.rating > 0.0) existing.rating else center.rating,
                    providesHomeCollection = existing.providesHomeCollection || center.providesHomeCollection,
                    accreditation = existing.accreditation.ifBlank { center.accreditation },
                    operatingHours = existing.operatingHours.ifBlank { center.operatingHours },
                    testsOffered = mergedTests,
                    latitude = if (existing.latitude != 0.0) existing.latitude else center.latitude,
                    longitude = if (existing.longitude != 0.0) existing.longitude else center.longitude
                )
                centersByKey[existing.name.trim().lowercase()] = updated
            } else {
                val safeId = if (center.id in usedIds) "${source}_${center.id}" else center.id
                usedIds.add(safeId)
                centersByKey[normalizedName] = center.copy(id = safeId)
            }
        }

        for ((source, list) in centerLists) {
            list.forEach { upsertCenter(source, it) }
        }

        // Weave standalone & subcollection lab tests into matching diagnostic centers or hospitals
        for (linked in linkedTests) {
            val matchedKeys = mutableSetOf<String>()

            // 1. Match against existing diagnostic centers by ID or name
            for ((key, center) in centersByKey) {
                val idMatches = linked.centerIds.any { id ->
                    center.id.equals(id, ignoreCase = true) ||
                        center.id.endsWith("_$id", ignoreCase = true)
                }
                val nameMatches = linked.centerName.isNotBlank() &&
                    center.name.trim().equals(linked.centerName.trim(), ignoreCase = true)
                if (idMatches || nameMatches) {
                    matchedKeys.add(key)
                }
            }

            // 2. If not found in diagnostic centers, check if it belongs to a hospital/clinic in facilities
            if (matchedKeys.isEmpty()) {
                val matchedFacility = facilityLookup.firstOrNull { fac ->
                    linked.centerIds.any { id ->
                        fac.id.equals(id, ignoreCase = true) || fac.id.endsWith("_$id", ignoreCase = true)
                    } || (linked.centerName.isNotBlank() && fac.name.trim().equals(linked.centerName.trim(), ignoreCase = true))
                }
                if (matchedFacility != null) {
                    upsertCenter(
                        "facility_lab",
                        DiagnosticCenter(
                            id = matchedFacility.id,
                            name = matchedFacility.name,
                            address = matchedFacility.address,
                            distanceKm = matchedFacility.distanceKm,
                            rating = matchedFacility.rating,
                            providesHomeCollection = matchedFacility.providesHomeCollection,
                            accreditation = matchedFacility.accreditation,
                            operatingHours = if (matchedFacility.isOpen24x7) "24x7" else "",
                            testsOffered = listOf(linked.test),
                            latitude = matchedFacility.latitude,
                            longitude = matchedFacility.longitude
                        )
                    )
                    continue
                }
            }

            if (matchedKeys.isNotEmpty()) {
                for (key in matchedKeys) {
                    val center = centersByKey[key] ?: continue
                    val combinedTests = (center.testsOffered + linked.test)
                        .distinctBy { it.name.trim().lowercase() }
                    centersByKey[key] = center.copy(testsOffered = combinedTests)
                }
            } else {
                // 3. Standalone backend lab test with a custom lab name or no center attached yet
                val synthName = linked.centerName.ifBlank { "Partner Diagnostic Lab Tests" }
                val synthId = linked.centerIds.firstOrNull()?.takeIf { it.isNotBlank() }
                    ?: "lab_${synthName.lowercase().replace(Regex("[^a-z0-9]+"), "_")}"
                upsertCenter(
                    "linked_lab",
                    DiagnosticCenter(
                        id = synthId,
                        name = synthName,
                        providesHomeCollection = true,
                        testsOffered = listOf(linked.test)
                    )
                )
            }
        }

        return centersByKey.values.toList()
    }

    fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Nidanmitra data.")
    }

    fun getCurrentUser() = auth.currentUser

    // -------------------------------------------------------------
    // LIVE BACKEND DIRECTORY & CATALOG STREAMS (CLOUD FIRESTORE)
    // -------------------------------------------------------------
    fun observeSpecialists(): Flow<List<Specialist>> = flow {
        requireUserId()
        val collections = listOf(
            "specialists",
            "doctors",
            "doctor_profiles",
            "registered_doctors",
            "physicians",
            "practitioners"
        )
        val flows = collections.map { name -> observeCatalogCollection(name) { it.toSpecialistSafe() } }
        combine(flows) { arrays ->
            arrays.flatMap { it }
                .distinctBy { "${it.id}_${it.name.trim().lowercase()}" }
                .sortedBy { it.name.lowercase() }
        }.collect { emit(it) }
    }

    fun observeFacilities(): Flow<List<NearbyFacility>> = flow {
        requireUserId()
        val directHospitalCollections = listOf(
            "facilities",
            "hospitals",
            "registered_hospitals",
            "hospital_registrations",
            "hospital_profiles",
            "clinics",
            "medical_centers",
            "medical_centres",
            "healthcare_facilities"
        )
        val genericProviderCollections = listOf(
            "providers",
            "healthcare_providers",
            "partners",
            "organizations"
        )
        val directFlows = directHospitalCollections.map { col ->
            observeCatalogCollection(col) { it.toNearbyFacilitySafe("HOSPITAL", requireMedicalTypeHint = false) }
                .map { col to it }
        }
        val providerFlows = genericProviderCollections.map { col ->
            observeCatalogCollection(col) { it.toNearbyFacilitySafe("HOSPITAL", requireMedicalTypeHint = true) }
                .map { col to it }
        }
        combine(directFlows + providerFlows) { pairs ->
            mergeFacilities(pairs.toList())
        }.collect { emit(it) }
    }

    fun observeDiagnosticCenters(): Flow<List<DiagnosticCenter>> = flow {
        requireUserId()
        val dedicatedLabCollections = listOf(
            "diagnostic_centers",
            "diagnosticCenters",
            "diagnostic_centres",
            "diagnosticCentres",
            "diagnostic_labs",
            "diagnosticLabs",
            "diagnostics",
            "labs",
            "pathology_labs",
            "pathologyLabs",
            "diagnostic_profiles"
        )
        val facilityDerivedCollections = listOf(
            "facilities",
            "hospitals",
            "registered_hospitals",
            "hospital_registrations",
            "hospital_profiles",
            "clinics",
            "medical_centers",
            "medical_centres",
            "providers",
            "healthcare_providers",
            "partners",
            "organizations"
        )
        val topLevelLabTestCollections = listOf(
            "lab_tests",
            "labTests",
            "diagnostic_tests",
            "diagnosticTests",
            "tests",
            "pathology_tests",
            "pathologyTests",
            "medical_tests",
            "medicalTests",
            "test_packages",
            "testPackages",
            "health_packages",
            "healthPackages",
            "packages"
        )
        val subcollectionLabTestGroups = listOf(
            "lab_tests",
            "labTests",
            "diagnostic_tests",
            "diagnosticTests",
            "tests",
            "testsOffered",
            "tests_offered"
        )

        val dedicatedCenterFlows = dedicatedLabCollections.map { col ->
            observeCatalogCollection(col) { it.toDiagnosticCenterSafe() }.map { col to it }
        }
        val derivedCenterFlows = facilityDerivedCollections.map { col ->
            observeCatalogCollection(col) { it.toFacilityDiagnosticCenterIfApplicable() }.map { col to it }
        }

        val allCenterListsFlow: Flow<List<Pair<String, List<DiagnosticCenter>>>> =
            combine(dedicatedCenterFlows + derivedCenterFlows) { pairs -> pairs.toList() }

        val facilityLookupFlow = observeFacilities().onStart { emit(emptyList()) }

        // Direct top-level collections work with standard top-level Firestore rules,
        // while collectionGroup queries act as an additive fallback for nested subcollections.
        val topLevelTestFlows = topLevelLabTestCollections.map { col ->
            observeCatalogCollection(col) { it.toStandaloneLabTestSafe() }
        }
        val groupTestFlows = subcollectionLabTestGroups.map { grp ->
            observeCatalogCollectionGroup(grp) { it.toStandaloneLabTestSafe() }
        }
        val allLinkedTestsFlow: Flow<List<BackendLinkedLabTest>> =
            combine(topLevelTestFlows + groupTestFlows) { arrays ->
                arrays.flatMap { it }.distinctBy {
                    "${it.parentDocId}_${it.centerIds.joinToString(",")}_${it.centerName.lowercase()}_${it.test.name.trim().lowercase()}"
                }
            }

        combine(
            allCenterListsFlow,
            facilityLookupFlow,
            allLinkedTestsFlow
        ) { centerLists, facilityLookup, linkedTests ->
            mergeDiagnosticCentersAndTests(
                centerLists = centerLists,
                facilityLookup = facilityLookup,
                linkedTests = linkedTests
            )
        }.collect { emit(it) }
    }

    fun observeAmbulances(): Flow<List<AmbulanceService>> = flow {
        requireUserId()
        val collections = listOf("ambulances", "ambulance_services", "ambulanceServices", "emergency_vehicles")
        val flows = collections.map { col -> observeCatalogCollection(col) { it.toAmbulanceServiceSafe() } }
        combine(flows) { arrays ->
            arrays.flatMap { it }.distinctBy { "${it.id}_${it.name.trim().lowercase()}_${it.vehicleNumber.trim().lowercase()}" }
        }.collect { emit(it) }
    }

    fun observeHomeCareServices(): Flow<List<HomeCareService>> = flow {
        requireUserId()
        val collections = listOf("home_care_services", "homeCareServices", "home_care")
        val flows = collections.map { col -> observeCatalogCollection(col) { it.toHomeCareServiceSafe() } }
        combine(flows) { arrays ->
            arrays.flatMap { it }.distinctBy { it.title.trim().lowercase() }
        }.collect { emit(it) }
    }

    fun observeInsurancePartners(): Flow<List<InsurancePartner>> = flow {
        requireUserId()
        val collections = listOf("insurance_partners", "insurancePartners")
        val flows = collections.map { col -> observeCatalogCollection(col) { it.toInsurancePartnerSafe() } }
        combine(flows) { arrays ->
            arrays.flatMap { it }.distinctBy { it.name.trim().lowercase() }
        }.collect { emit(it) }
    }

    fun observeProcedureGuides(): Flow<List<ProcedureGuide>> = flow {
        requireUserId()
        val collections = listOf("procedure_guides", "procedureGuides")
        val flows = collections.map { col -> observeCatalogCollection(col) { it.toProcedureGuideSafe() } }
        combine(flows) { arrays ->
            arrays.flatMap { it }.distinctBy { it.title.trim().lowercase() }
        }.collect { emit(it) }
    }

    fun observeSpecialties(): Flow<List<MedicalSpecialtyItem>> = flow {
        requireUserId()
        val collections = listOf("specialties", "medical_specialties", "departments")
        val flows = collections.map { col -> observeCatalogCollection(col) { it.toMedicalSpecialtyItemSafe() } }
        combine(flows) { arrays ->
            arrays.flatMap { it }.distinctBy { it.name.trim().lowercase() }
        }.collect { emit(it) }
    }

    // -------------------------------------------------------------
    // PATIENT PROFILE & LOCATION
    // -------------------------------------------------------------
    suspend fun getOrCreateUserProfile(): UserProfile {
        val uid = requireUserId()
        val docRef = db.collection("users").document(uid)
        val snapshot = docRef.get().await()
        if (snapshot.exists()) {
            return snapshot.toObject(UserProfile::class.java) ?: UserProfile(
                userId = uid,
                email = auth.currentUser?.email ?: "",
                displayName = auth.currentUser?.displayName ?: "Nidanmitra Patient",
                role = UserRole.PATIENT.name
            )
        } else {
            val profile = UserProfile(
                userId = uid,
                email = auth.currentUser?.email ?: "",
                displayName = auth.currentUser?.displayName ?: "Nidanmitra Patient",
                role = UserRole.PATIENT.name,
                onboardingCompleted = false
            )
            docRef.set(
                mapOf(
                    "userId" to profile.userId,
                    "email" to profile.email,
                    "displayName" to profile.displayName,
                    "role" to UserRole.PATIENT.name,
                    "phone" to profile.phone,
                    "age" to profile.age,
                    "gender" to profile.gender,
                    "bloodGroup" to profile.bloodGroup,
                    "allergies" to profile.allergies,
                    "chronicConditions" to profile.chronicConditions,
                    "emergencyContactName" to profile.emergencyContactName,
                    "emergencyContactPhone" to profile.emergencyContactPhone,
                    "locationArea" to profile.locationArea,
                    "savedAddress" to profile.savedAddress,
                    "onboardingCompleted" to false,
                    "insurancePolicies" to emptyList<Map<String, Any>>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            return profile
        }
    }

    fun observeUserProfile(): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        db.collection("users").document(uid)
            .snapshots()
            .map { it.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                handleStreamError(error, "profile")
                emit(null)
            }
            .collect { emit(it) }
    }

    suspend fun updateUserProfile(profile: UserProfile) {
        val uid = requireUserId()
        val email = profile.email.ifBlank { auth.currentUser?.email ?: "" }
        db.collection("users").document(uid).set(
            mapOf(
                "userId" to uid,
                "email" to email,
                "role" to UserRole.PATIENT.name,
                "displayName" to profile.displayName,
                "phone" to profile.phone,
                "age" to profile.age,
                "gender" to profile.gender,
                "bloodGroup" to profile.bloodGroup,
                "allergies" to profile.allergies,
                "chronicConditions" to profile.chronicConditions,
                "emergencyContactName" to profile.emergencyContactName,
                "emergencyContactPhone" to profile.emergencyContactPhone,
                "savedAddress" to profile.savedAddress,
                "locationArea" to profile.locationArea,
                "onboardingCompleted" to true,
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            SetOptions.merge()
        ).await()
    }

    suspend fun skipOnboarding() {
        val uid = requireUserId()
        db.collection("users").document(uid).set(
            mapOf(
                "userId" to uid,
                "email" to (auth.currentUser?.email ?: ""),
                "displayName" to (auth.currentUser?.displayName ?: "Nidanmitra Patient"),
                "role" to UserRole.PATIENT.name,
                "onboardingCompleted" to true,
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            SetOptions.merge()
        ).await()
    }

    suspend fun updateLocation(area: String, address: String) {
        val uid = requireUserId()
        db.collection("users").document(uid).set(
            mapOf(
                "userId" to uid,
                "locationArea" to area,
                "savedAddress" to address,
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            SetOptions.merge()
        ).await()
    }

    // -------------------------------------------------------------
    // CONSUMER-ADDED INSURANCE POLICIES (stored on users/{uid})
    // -------------------------------------------------------------
    private fun UserInsurancePolicy.toFirestoreMap(): Map<String, Any> = mapOf(
        "id" to id,
        "insurerName" to insurerName,
        "planName" to planName,
        "policyNumber" to policyNumber,
        "policyType" to policyType,
        "sumInsured" to sumInsured,
        "validUntil" to validUntil,
        "coveredMembers" to coveredMembers,
        "cardAttachmentPath" to cardAttachmentPath,
        "cardAttachmentName" to cardAttachmentName,
        "cardFileType" to cardFileType
    )

    suspend fun saveUserInsurancePolicies(policies: List<UserInsurancePolicy>) {
        val uid = requireUserId()
        db.collection("users").document(uid).set(
            mapOf(
                "userId" to uid,
                "insurancePolicies" to policies.map { it.toFirestoreMap() },
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            SetOptions.merge()
        ).await()
    }

    suspend fun submitInsuranceInquiry(
        partnerName: String,
        planName: String,
        inquiryType: String,
        coverageAmount: String,
        membersInfo: String,
        preferredPhone: String,
        notes: String
    ) {
        val uid = requireUserId()
        val subject = "$inquiryType: $partnerName${if (planName.isNotBlank()) " ($planName)" else ""}"
        val details = buildString {
            append("Insurer: $partnerName")
            if (planName.isNotBlank()) append(" • Plan: $planName")
            if (coverageAmount.isNotBlank()) append(" • Cover: $coverageAmount")
            if (membersInfo.isNotBlank()) append(" • Members: $membersInfo")
            if (preferredPhone.isNotBlank()) append(" • Callback: $preferredPhone")
            if (notes.isNotBlank()) append("\nNotes: $notes")
        }
        db.collection("support_tickets").document().set(
            mapOf(
                "patientId" to uid,
                "category" to "Insurance $inquiryType",
                "subject" to subject,
                "description" to details,
                "status" to "OPEN",
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
        createNotification(
            title = "Insurance Request Received",
            message = "Nidanmitra Insurance Desk received your $inquiryType request for $partnerName. An advisor will contact you shortly.",
            category = "PAYMENT"
        )
    }

    // -------------------------------------------------------------
    // FAMILY PROFILES
    // -------------------------------------------------------------
    fun observeFamilyMembers(): Flow<List<FamilyMember>> = flow {
        val uid = requireUserId()
        db.collection("family_profiles")
            .whereEqualTo("patientId", uid)
            .snapshots()
            .map { it.toEstimatedObjects(FamilyMember::class.java) }
            .catch { error ->
                handleStreamError(error, "family members")
                emit(emptyList())
            }
            .collect { emit(it) }
    }

    suspend fun addFamilyMember(member: FamilyMember) {
        val uid = requireUserId()
        val docRef = db.collection("family_profiles").document()
        docRef.set(
            mapOf(
                "patientId" to uid,
                "name" to member.name,
                "relationship" to member.relationship,
                "age" to member.age,
                "gender" to member.gender,
                "bloodGroup" to member.bloodGroup,
                "allergies" to member.allergies,
                "phone" to member.phone,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun deleteFamilyMember(memberId: String) {
        db.collection("family_profiles").document(memberId).delete().await()
    }

    // -------------------------------------------------------------
    // APPOINTMENTS & PAYMENTS
    // -------------------------------------------------------------
    fun observePatientAppointments(): Flow<List<Appointment>> = flow {
        val uid = requireUserId()
        db.collection("appointments")
            .whereEqualTo("patientId", uid)
            .snapshots()
            .map { snap ->
                snap.toEstimatedObjects(Appointment::class.java)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                handleStreamError(error, "appointments")
                emit(emptyList())
            }
            .collect { emit(it) }
    }

    suspend fun scheduleAppointment(appointment: Appointment) {
        val uid = requireUserId()
        val docRef = db.collection("appointments").document()
        val paymentStatus = if (appointment.paymentMethod.contains("Clinic", ignoreCase = true)) "PAY_AT_COUNTER" else "PAID"
        docRef.set(
            mapOf(
                "patientId" to uid,
                "patientName" to appointment.patientName.ifBlank { auth.currentUser?.displayName ?: "Patient" },
                "familyMemberName" to appointment.familyMemberName,
                "specialistId" to appointment.specialistId,
                "specialistName" to appointment.specialistName,
                "specialty" to appointment.specialty,
                "clinicHospital" to appointment.clinicHospital,
                "date" to appointment.date,
                "timeSlot" to appointment.timeSlot,
                "mode" to appointment.mode,
                "status" to "SCHEDULED",
                "notes" to appointment.notes,
                "prescription" to "",
                "consultationFee" to appointment.consultationFee,
                "paymentStatus" to paymentStatus,
                "paymentMethod" to appointment.paymentMethod,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        recordPaymentInternal(
            title = "Consultation: ${appointment.specialistName}",
            providerName = appointment.clinicHospital,
            category = "APPOINTMENT",
            billingForName = appointment.familyMemberName,
            amount = appointment.consultationFee,
            paymentMethod = appointment.paymentMethod,
            status = paymentStatus
        )

        createNotification(
            title = "Appointment Confirmed",
            message = "${appointment.specialistName} (${appointment.specialty}) booked for ${appointment.familyMemberName} on ${appointment.date} at ${appointment.timeSlot}.",
            category = "BOOKING"
        )
    }

    suspend fun rescheduleAppointment(appointmentId: String, newDate: String, newSlot: String) {
        db.collection("appointments").document(appointmentId).update(
            mapOf(
                "date" to newDate,
                "timeSlot" to newSlot,
                "status" to "SCHEDULED",
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        createNotification(
            title = "Appointment Rescheduled",
            message = "Your appointment was rescheduled to $newDate at $newSlot.",
            category = "BOOKING"
        )
    }

    suspend fun cancelAppointment(appointmentId: String) {
        db.collection("appointments").document(appointmentId).update(
            mapOf(
                "status" to "CANCELLED",
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        createNotification(
            title = "Appointment Cancelled",
            message = "Your consultation has been cancelled. Any online payment will be refunded in 3–5 business days.",
            category = "BOOKING"
        )
    }

    // -------------------------------------------------------------
    // DIAGNOSTIC LABS & HOME COLLECTION
    // -------------------------------------------------------------
    fun observePatientDiagnosticBookings(): Flow<List<DiagnosticBooking>> = flow {
        val uid = requireUserId()
        db.collection("diagnostic_bookings")
            .whereEqualTo("patientId", uid)
            .snapshots()
            .map { snap ->
                snap.toEstimatedObjects(DiagnosticBooking::class.java)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                handleStreamError(error, "diagnostic bookings")
                emit(emptyList())
            }
            .collect { emit(it) }
    }

    suspend fun bookDiagnosticTest(
        center: DiagnosticCenter,
        test: DiagnosticTest,
        scheduledDate: String,
        scheduledTime: String,
        collectionType: String,
        collectionAddress: String,
        familyMemberName: String,
        paymentMethod: String
    ) {
        val uid = requireUserId()
        val docRef = db.collection("diagnostic_bookings").document()
        val paymentStatus = if (paymentMethod.contains("Doorstep", ignoreCase = true) || paymentMethod.contains("Clinic", ignoreCase = true)) {
            "PAY_AT_COUNTER"
        } else {
            "PAID"
        }
        docRef.set(
            mapOf(
                "patientId" to uid,
                "patientName" to (auth.currentUser?.displayName ?: "Patient"),
                "familyMemberName" to familyMemberName,
                "centerId" to center.id,
                "centerName" to center.name,
                "testId" to test.id,
                "testName" to test.name,
                "testCategory" to test.category,
                "scheduledDate" to scheduledDate,
                "scheduledTime" to scheduledTime,
                "collectionType" to collectionType,
                "collectionAddress" to collectionAddress,
                "status" to "BOOKED",
                "resultSummary" to if (collectionType == "HOME_COLLECTION") {
                    "Phlebotomist assigned for home pickup ($scheduledTime)."
                } else {
                    "Lab visit confirmed. Follow test prep guidelines."
                },
                "abnormalFlag" to false,
                "cost" to test.price,
                "paymentStatus" to paymentStatus,
                "paymentMethod" to paymentMethod,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        recordPaymentInternal(
            title = "Lab Test: ${test.name}",
            providerName = center.name,
            category = "DIAGNOSTIC",
            billingForName = familyMemberName,
            amount = test.price,
            paymentMethod = paymentMethod,
            status = paymentStatus
        )

        createNotification(
            title = if (collectionType == "HOME_COLLECTION") "Home Sample Collection Scheduled" else "Diagnostic Test Booked",
            message = "${test.name} for $familyMemberName on $scheduledDate ($scheduledTime) at ${center.name}.",
            category = "LAB"
        )
    }

    suspend fun rescheduleDiagnosticBooking(bookingId: String, newDate: String, newTime: String) {
        db.collection("diagnostic_bookings").document(bookingId).update(
            mapOf(
                "scheduledDate" to newDate,
                "scheduledTime" to newTime,
                "status" to "BOOKED",
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        createNotification(
            title = "Lab Booking Rescheduled",
            message = "Diagnostic test slot updated to $newDate ($newTime).",
            category = "LAB"
        )
    }

    suspend fun cancelDiagnosticBooking(bookingId: String) {
        db.collection("diagnostic_bookings").document(bookingId).update(
            mapOf(
                "status" to "CANCELLED",
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        createNotification(
            title = "Diagnostic Booking Cancelled",
            message = "Your diagnostic test booking has been cancelled.",
            category = "LAB"
        )
    }

    // -------------------------------------------------------------
    // HOME HEALTHCARE SERVICES
    // -------------------------------------------------------------
    fun observeHomeCareBookings(): Flow<List<HomeCareBooking>> = flow {
        val uid = requireUserId()
        db.collection("home_care_bookings")
            .whereEqualTo("patientId", uid)
            .snapshots()
            .map { snap ->
                snap.toEstimatedObjects(HomeCareBooking::class.java)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                handleStreamError(error, "home care bookings")
                emit(emptyList())
            }
            .collect { emit(it) }
    }

    suspend fun bookHomeCare(
        service: HomeCareService,
        memberName: String,
        visitAddress: String,
        scheduledDate: String,
        timeWindow: String,
        notes: String,
        paymentMethod: String
    ) {
        val uid = requireUserId()
        val docRef = db.collection("home_care_bookings").document()
        val paymentStatus = if (paymentMethod.contains("Doorstep", ignoreCase = true)) "PAY_AT_COUNTER" else "PAID"
        docRef.set(
            mapOf(
                "patientId" to uid,
                "patientName" to (auth.currentUser?.displayName ?: "Patient"),
                "memberName" to memberName,
                "serviceId" to service.id,
                "serviceTitle" to service.title,
                "serviceCategory" to service.category,
                "providerTeam" to service.providerTeam,
                "visitAddress" to visitAddress,
                "scheduledDate" to scheduledDate,
                "timeWindow" to timeWindow,
                "notes" to notes,
                "status" to "SCHEDULED",
                "cost" to service.price,
                "paymentStatus" to paymentStatus,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        recordPaymentInternal(
            title = "Home Care: ${service.title}",
            providerName = service.providerTeam,
            category = "HOME_CARE",
            billingForName = memberName,
            amount = service.price,
            paymentMethod = paymentMethod,
            status = paymentStatus
        )

        createNotification(
            title = "Home Healthcare Scheduled",
            message = "${service.title} for $memberName on $scheduledDate ($timeWindow).",
            category = "BOOKING"
        )
    }

    suspend fun rescheduleHomeCare(bookingId: String, newDate: String, newWindow: String) {
        db.collection("home_care_bookings").document(bookingId).update(
            mapOf(
                "scheduledDate" to newDate,
                "timeWindow" to newWindow,
                "status" to "SCHEDULED",
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        createNotification(
            title = "Home Care Rescheduled",
            message = "Home healthcare visit updated to $newDate ($newWindow).",
            category = "BOOKING"
        )
    }

    suspend fun cancelHomeCare(bookingId: String) {
        db.collection("home_care_bookings").document(bookingId).update(
            mapOf(
                "status" to "CANCELLED",
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    // -------------------------------------------------------------
    // AMBULANCE & EMERGENCY DISPATCH
    // -------------------------------------------------------------
    fun observePatientAmbulanceRequests(): Flow<List<AmbulanceRequest>> = flow {
        val uid = requireUserId()
        db.collection("ambulance_requests")
            .whereEqualTo("patientId", uid)
            .snapshots()
            .map { snap ->
                snap.toEstimatedObjects(AmbulanceRequest::class.java)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                handleStreamError(error, "ambulance requests")
                emit(emptyList())
            }
            .collect { emit(it) }
    }

    suspend fun requestAmbulance(
        pickupAddress: String,
        emergencyType: String,
        ambulanceType: String,
        patientPhone: String,
        nearestHospital: String = "",
        selectedAmbulance: AmbulanceService? = null
    ): String {
        val uid = requireUserId()
        val docRef = db.collection("ambulance_requests").document()
        val destinationHospital = selectedAmbulance?.hospitalName?.takeIf { it.isNotBlank() }
            ?: nearestHospital.ifBlank { "Nearest 24/7 Emergency Hospital" }
        val resolvedVehicle = selectedAmbulance?.vehicleNumber?.takeIf { it.isNotBlank() }
            ?: selectedAmbulance?.name?.takeIf { it.isNotBlank() }
            ?: "Pending Assignment"
        val resolvedDriver = selectedAmbulance?.driverName?.takeIf { it.isNotBlank() }
            ?: selectedAmbulance?.name?.takeIf { it.isNotBlank() }
            ?: "108 EMS Dispatch Queue"
        val resolvedDriverPhone = selectedAmbulance?.driverPhone?.takeIf { it.isNotBlank() } ?: "108"
        val resolvedEta = selectedAmbulance?.estimatedResponseMinutes?.takeIf { it > 0 }?.toLong() ?: 0L
        val resolvedType = selectedAmbulance?.serviceType?.takeIf { it.isNotBlank() } ?: ambulanceType

        docRef.set(
            mapOf(
                "patientId" to uid,
                "patientName" to (auth.currentUser?.displayName ?: "Emergency Patient"),
                "patientPhone" to patientPhone,
                "pickupAddress" to pickupAddress,
                "emergencyType" to emergencyType,
                "ambulanceType" to resolvedType,
                "status" to "DISPATCHED",
                "vehicleNumber" to resolvedVehicle,
                "driverName" to resolvedDriver,
                "driverPhone" to resolvedDriverPhone,
                "etaMinutes" to resolvedEta,
                "hospitalDestination" to destinationHospital,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        val ambulanceLabel = if (resolvedType == "ADVANCED_CARDIAC") "ICU / Cardiac (ACLS)" else "Basic Medical (BLS)"
        createNotification(
            title = "Emergency Ambulance Requested",
            message = "$ambulanceLabel ambulance ($resolvedVehicle) requested for $pickupAddress -> $destinationHospital.",
            category = "EMERGENCY"
        )
        return docRef.id
    }

    suspend fun updateAmbulanceStatus(requestId: String, status: String, etaMinutes: Long = 0L) {
        val updates = mutableMapOf<String, Any>(
            "status" to status,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (etaMinutes > 0) updates["etaMinutes"] = etaMinutes
        db.collection("ambulance_requests").document(requestId).update(updates).await()
    }

    // -------------------------------------------------------------
    // PAYMENTS & RECEIPTS
    // -------------------------------------------------------------
    fun observePaymentRecords(): Flow<List<PaymentRecord>> = flow {
        val uid = requireUserId()
        db.collection("payments")
            .whereEqualTo("patientId", uid)
            .snapshots()
            .map { snap ->
                snap.toEstimatedObjects(PaymentRecord::class.java)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                handleStreamError(error, "payments")
                emit(emptyList())
            }
            .collect { emit(it) }
    }

    private suspend fun recordPaymentInternal(
        title: String,
        providerName: String,
        category: String,
        billingForName: String,
        amount: Double,
        paymentMethod: String,
        status: String
    ) {
        val uid = requireUserId()
        val txnRef = "TXN-${(100000..999999).random()}"
        db.collection("payments").document().set(
            mapOf(
                "patientId" to uid,
                "title" to title,
                "providerName" to providerName,
                "category" to category,
                "billingForName" to billingForName,
                "amount" to amount,
                "paymentMethod" to paymentMethod,
                "status" to status,
                "transactionRef" to txnRef,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    // -------------------------------------------------------------
    // NOTIFICATIONS
    // -------------------------------------------------------------
    fun observeNotifications(): Flow<List<AppNotification>> = flow {
        val uid = requireUserId()
        db.collection("notifications")
            .whereEqualTo("patientId", uid)
            .snapshots()
            .map { snap ->
                snap.toEstimatedObjects(AppNotification::class.java)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                handleStreamError(error, "notifications")
                emit(emptyList())
            }
            .collect { emit(it) }
    }

    suspend fun createNotification(title: String, message: String, category: String) {
        val uid = auth.currentUser?.uid ?: return
        try {
            db.collection("notifications").document().set(
                mapOf(
                    "patientId" to uid,
                    "title" to title,
                    "message" to message,
                    "category" to category,
                    "isRead" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: Exception) {
            Log.w("HealthcareRepo", "Notification insert warning: ${e.message}")
        }
    }

    suspend fun markNotificationRead(notificationId: String) {
        db.collection("notifications").document(notificationId).update("isRead", true).await()
    }

    suspend fun markAllNotificationsRead(ids: List<String>) {
        ids.forEach { id ->
            try {
                db.collection("notifications").document(id).update("isRead", true).await()
            } catch (_: Exception) {
            }
        }
    }

    // -------------------------------------------------------------
    // REVIEWS
    // -------------------------------------------------------------
    fun observeReviews(): Flow<List<Review>> = flow {
        requireUserId()
        db.collection("reviews")
            .snapshots()
            .map { snap ->
                snap.toEstimatedObjects(Review::class.java)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                handleStreamError(error, "reviews")
                emit(emptyList())
            }
            .collect { emit(it) }
    }

    suspend fun submitReview(
        targetId: String,
        targetName: String,
        targetType: String,
        rating: Int,
        comment: String
    ) {
        val uid = requireUserId()
        db.collection("reviews").document().set(
            mapOf(
                "patientId" to uid,
                "patientName" to (auth.currentUser?.displayName ?: "Verified Patient"),
                "targetId" to targetId,
                "targetName" to targetName,
                "targetType" to targetType,
                "rating" to rating,
                "comment" to comment,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    // -------------------------------------------------------------
    // HELP & SUPPORT TICKETS
    // -------------------------------------------------------------
    fun observeSupportTickets(): Flow<List<SupportTicket>> = flow {
        val uid = requireUserId()
        db.collection("support_tickets")
            .whereEqualTo("patientId", uid)
            .snapshots()
            .map { snap ->
                snap.toEstimatedObjects(SupportTicket::class.java)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                handleStreamError(error, "support tickets")
                emit(emptyList())
            }
            .collect { emit(it) }
    }

    suspend fun submitSupportTicket(category: String, subject: String, description: String) {
        val uid = requireUserId()
        db.collection("support_tickets").document().set(
            mapOf(
                "patientId" to uid,
                "category" to category,
                "subject" to subject,
                "description" to description,
                "status" to "OPEN",
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
        createNotification(
            title = "Support Ticket Created",
            message = "Ticket '$subject' ($category) received. Care support responds within 2 hours.",
            category = "SUPPORT"
        )
    }

    // -------------------------------------------------------------
    // INSURANCE CLAIMS
    // -------------------------------------------------------------
    fun observePatientInsuranceClaims(): Flow<List<InsuranceClaim>> = flow {
        val uid = requireUserId()
        db.collection("insurance_claims")
            .whereEqualTo("patientId", uid)
            .snapshots()
            .map { snap ->
                snap.toEstimatedObjects(InsuranceClaim::class.java)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                handleStreamError(error, "insurance claims")
                emit(emptyList())
            }
            .collect { emit(it) }
    }

    suspend fun submitInsuranceClaim(claim: InsuranceClaim) {
        val uid = requireUserId()
        val docRef = db.collection("insurance_claims").document()
        docRef.set(
            mapOf(
                "patientId" to uid,
                "patientName" to (auth.currentUser?.displayName ?: "Policy Holder"),
                "policyNumber" to claim.policyNumber,
                "insuranceProvider" to claim.insuranceProvider,
                "hospitalName" to claim.hospitalName,
                "procedureName" to claim.procedureName,
                "claimedAmount" to claim.claimedAmount,
                "approvedAmount" to 0.0,
                "status" to "SUBMITTED",
                "claimType" to claim.claimType,
                "documentReference" to claim.documentReference,
                "reviewerNotes" to "Under initial verification by claims team.",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        createNotification(
            title = "Insurance Claim Submitted",
            message = "Cashless claim for ${claim.procedureName} (₹${claim.claimedAmount.toInt()}) submitted.",
            category = "PAYMENT"
        )
    }

    // -------------------------------------------------------------
    // MEDICAL RECORDS (DIGITAL HEALTH LOCKER)
    // -------------------------------------------------------------
    fun observeMedicalRecords(): Flow<List<MedicalRecord>> = flow {
        val uid = requireUserId()
        db.collection("medical_records")
            .whereEqualTo("patientId", uid)
            .snapshots()
            .map { snap ->
                snap.toEstimatedObjects(MedicalRecord::class.java)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                handleStreamError(error, "medical records")
                emit(emptyList())
            }
            .collect { emit(it) }
    }

    suspend fun addMedicalRecord(record: MedicalRecord) {
        val uid = requireUserId()
        val docRef = db.collection("medical_records").document()
        docRef.set(
            mapOf(
                "patientId" to uid,
                "memberName" to record.memberName,
                "title" to record.title,
                "category" to record.category,
                "doctorOrFacility" to record.doctorOrFacility,
                "recordDate" to record.recordDate,
                "summary" to record.summary,
                "keyMetrics" to record.keyMetrics,
                "fileType" to record.fileType,
                "attachmentPath" to record.attachmentPath,
                "attachmentName" to record.attachmentName,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    // -------------------------------------------------------------
    // SECURE REAL-TIME MESSAGING
    // -------------------------------------------------------------
    fun observeConsultationMessages(consultationId: String): Flow<List<ChatMessage>> = flow {
        val uid = requireUserId()
        val sentFlow = db.collection("chat_messages")
            .whereEqualTo("senderId", uid)
            .snapshots()
            .map { it.toEstimatedObjects(ChatMessage::class.java) }
            .catch { error ->
                handleStreamError(error, "sent chat messages")
                emit(emptyList())
            }
        val receivedFlow = db.collection("chat_messages")
            .whereEqualTo("recipientId", uid)
            .snapshots()
            .map { it.toEstimatedObjects(ChatMessage::class.java) }
            .catch { error ->
                handleStreamError(error, "received chat messages")
                emit(emptyList())
            }

        combine(sentFlow, receivedFlow) { sent, received ->
            (sent + received)
                .distinctBy { it.id }
                .filter { it.consultationId == consultationId }
                .sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
        }.collect { emit(it) }
    }

    suspend fun sendChatMessage(
        consultationId: String,
        recipientId: String,
        recipientName: String,
        message: String,
        messageType: String = "TEXT",
        attachmentType: String = "",
        attachmentPath: String = "",
        attachmentName: String = ""
    ) {
        val uid = requireUserId()
        val docRef = db.collection("chat_messages").document()
        val resolvedType = if (attachmentPath.isNotBlank()) "PRESCRIPTION" else messageType
        val resolvedMessage = message.trim().ifBlank {
            if (attachmentPath.isNotBlank()) {
                "Shared prescription: ${attachmentName.ifBlank { "Medical Document" }}"
            } else {
                ""
            }
        }
        docRef.set(
            mapOf(
                "consultationId" to consultationId,
                "senderId" to uid,
                "senderName" to (auth.currentUser?.displayName ?: "Patient"),
                "senderRole" to "PATIENT",
                "recipientId" to recipientId,
                "recipientName" to recipientName,
                "message" to resolvedMessage,
                "isRead" to false,
                "messageType" to resolvedType,
                "attachmentType" to attachmentType,
                "attachmentPath" to attachmentPath,
                "attachmentName" to attachmentName,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    // -------------------------------------------------------------
    // SERVER-SIDE DATA WIPE & PERMANENT ACCOUNT DELETION
    // -------------------------------------------------------------
    private suspend fun deleteQueryDocuments(query: Query) {
        val snapshot = query.get().await()
        if (snapshot.isEmpty) return
        val docs = snapshot.documents
        docs.chunked(400).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { doc -> batch.delete(doc.reference) }
            batch.commit().await()
        }
    }

    /**
     * Permanently deletes all user-owned records, appointments, bookings, receipts,
     * medical records, claims, reviews, notifications, tickets, family profiles, and
     * chat messages from Cloud Firestore. When [includeUserProfileDoc] is true, also
     * deletes the user's primary `users/{uid}` document.
     */
    suspend fun clearAllUserDataAndBookings(includeUserProfileDoc: Boolean = false) {
        val uid = requireUserId()
        val patientScopedCollections = listOf(
            "family_profiles",
            "appointments",
            "ambulance_requests",
            "diagnostic_bookings",
            "home_care_bookings",
            "payments",
            "notifications",
            "reviews",
            "support_tickets",
            "insurance_claims",
            "medical_records"
        )
        for (collectionName in patientScopedCollections) {
            deleteQueryDocuments(
                db.collection(collectionName).whereEqualTo("patientId", uid)
            )
        }
        // Delete both sent and received consultation chat messages
        deleteQueryDocuments(
            db.collection("chat_messages").whereEqualTo("senderId", uid)
        )
        deleteQueryDocuments(
            db.collection("chat_messages").whereEqualTo("recipientId", uid)
        )

        val userDocRef = db.collection("users").document(uid)
        if (includeUserProfileDoc) {
            userDocRef.delete().await()
        } else {
            userDocRef.set(
                mapOf(
                    "userId" to uid,
                    "insurancePolicies" to emptyList<Map<String, Any>>(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()
        }
    }
}
