package com.example.data.repository

import android.util.Log
import com.example.data.model.AmbulanceService
import com.example.data.model.DiagnosticCenter
import com.example.data.model.DiagnosticTest
import com.example.data.model.HomeCareService
import com.example.data.model.InsurancePartner
import com.example.data.model.MedicalSpecialtyItem
import com.example.data.model.NearbyFacility
import com.example.data.model.ProcedureChecklistStep
import com.example.data.model.ProcedureGuide
import com.example.data.model.Specialist
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.GeoPoint
import com.google.firebase.firestore.QuerySnapshot

private const val MAPPER_TAG = "BackendCatalogMappers"

internal data class BackendLinkedLabTest(
    val test: DiagnosticTest,
    val parentDocId: String,
    val centerIds: List<String>,
    val centerName: String
)

internal fun <T> QuerySnapshot.mapDocumentsSafely(
    label: String,
    mapper: (DocumentSnapshot) -> T?
): List<T> {
    return documents.mapNotNull { doc ->
        try {
            mapper(doc)
        } catch (e: Exception) {
            Log.w(MAPPER_TAG, "Skipped malformed $label doc ${doc.id}: ${e.message}")
            null
        }
    }
}

private val NESTED_CONTAINER_KEYS = listOf(
    "details",
    "profile",
    "info",
    "basicInfo",
    "basic_info",
    "hospitalDetails",
    "hospital_details",
    "facilityDetails",
    "facility_details",
    "labDetails",
    "lab_details",
    "centreDetails",
    "centre_details",
    "centerDetails",
    "center_details",
    "doctorDetails",
    "doctor_details",
    "testDetails",
    "test_details",
    "contact",
    "contactInfo",
    "contact_info",
    "addressDetails",
    "address_details",
    "locationInfo",
    "location_info",
    "registration",
    "registrationDetails",
    "registration_details",
    "metadata"
)

/**
 * Flattens 1-level nested maps (e.g. `details`, `profile`, `contact`, `hospitalDetails`)
 * into a unified view without overriding top-level fields, so documents authored by a
 * separate admin web portal map reliably regardless of whether fields are nested.
 */
private fun Map<String, Any?>.flattenNestedInfoMaps(): Map<String, Any?> {
    val result = LinkedHashMap<String, Any?>(this.size + 8)
    result.putAll(this)
    for (nestedKey in NESTED_CONTAINER_KEYS) {
        val raw = this[nestedKey]
        if (raw is Map<*, *>) {
            for ((k, v) in raw) {
                val keyStr = k?.toString()?.takeIf { it.isNotBlank() } ?: continue
                if (!result.containsKey(keyStr) || result[keyStr] == null || (result[keyStr] as? String)?.isBlank() == true) {
                    result[keyStr] = v
                }
            }
        }
    }
    return result
}

private fun Map<String, Any?>.isDeletedOrRejected(): Boolean {
    if (firstBoolean("isDeleted", "is_deleted", "deleted", "archived", "isArchived", default = false)) {
        return true
    }
    val status = firstString("status", "approvalStatus", "approval_status", "registrationStatus", "registration_status", "state")
        .uppercase()
    if (status in setOf("REJECTED", "DELETED", "ARCHIVED", "SUSPENDED", "DISABLED", "BLOCKED", "REMOVED", "DECLINED")) {
        return true
    }
    return false
}

private fun Any?.asCleanString(): String? = when (this) {
    null -> null
    is String -> trim().takeIf { it.isNotEmpty() }
    is Number, is Boolean -> toString()
    else -> null
}

private fun Any?.asDoubleOrNull(): Double? = when (this) {
    is Number -> toDouble()
    is String -> trim()
        .replace(",", "")
        .replace("₹", "")
        .replace("Rs.", "", ignoreCase = true)
        .replace("INR", "", ignoreCase = true)
        .trim()
        .toDoubleOrNull()
    else -> null
}

private fun Any?.asIntOrNull(): Int? = when (this) {
    is Number -> toInt()
    is String -> asDoubleOrNull()?.toInt()
    else -> null
}

private fun Any?.asBooleanOrNull(): Boolean? = when (this) {
    is Boolean -> this
    is Number -> toInt() != 0
    is String -> when (trim().lowercase()) {
        "true", "yes", "1", "y", "available", "active", "open", "enabled", "approved", "verified" -> true
        "false", "no", "0", "n", "unavailable", "inactive", "closed", "busy", "disabled", "rejected" -> false
        else -> null
    }
    else -> null
}

private fun Any?.asStringList(): List<String> = when (this) {
    is List<*> -> mapNotNull { item ->
        when (item) {
            is Map<*, *> -> {
                val map = item.entries.associate { (k, v) -> k.toString() to v }
                map.firstString("name", "title", "label", "department", "specialty", "testName")
                    .takeIf { it.isNotBlank() }
            }
            else -> item.asCleanString()
        }
    }
    is String -> split(",", "|", "•", ";").map { it.trim() }.filter { it.isNotEmpty() }
    else -> emptyList()
}

private fun Map<String, Any?>.firstString(vararg keys: String, default: String = ""): String {
    for (key in keys) {
        val value = this[key].asCleanString()
        if (!value.isNullOrBlank()) return value
    }
    return default
}

private fun Map<String, Any?>.firstDouble(vararg keys: String, default: Double = 0.0): Double {
    for (key in keys) {
        val value = this[key].asDoubleOrNull()
        if (value != null && !value.isNaN()) return value
    }
    return default
}

private fun Map<String, Any?>.firstInt(vararg keys: String, default: Int = 0): Int {
    for (key in keys) {
        val value = this[key].asIntOrNull()
        if (value != null) return value
    }
    return default
}

private fun Map<String, Any?>.firstBoolean(vararg keys: String, default: Boolean = false): Boolean {
    for (key in keys) {
        val value = this[key].asBooleanOrNull()
        if (value != null) return value
    }
    return default
}

private fun Map<String, Any?>.firstStringList(
    vararg keys: String,
    default: List<String> = emptyList()
): List<String> {
    for (key in keys) {
        val list = this[key].asStringList()
        if (list.isNotEmpty()) return list
    }
    return default
}

private fun Map<String, Any?>.extractLatLng(): Pair<Double, Double> {
    val geoKeys = listOf("location", "coordinates", "geoPoint", "geo_point", "geo", "position", "latLng", "lat_lng")
    for (key in geoKeys) {
        val raw = this[key]
        if (raw is GeoPoint) {
            return raw.latitude to raw.longitude
        }
        if (raw is Map<*, *>) {
            val map = raw.entries.associate { (k, v) -> k.toString() to v }
            val lat = map.firstDouble("latitude", "lat", "_latitude", default = 0.0)
            val lng = map.firstDouble("longitude", "lng", "lon", "long", "_longitude", default = 0.0)
            if (lat != 0.0 || lng != 0.0) {
                return lat to lng
            }
        }
    }
    val lat = firstDouble("latitude", "lat", default = 0.0)
    val lng = firstDouble("longitude", "lng", "lon", "long", default = 0.0)
    return lat to lng
}

private fun Map<String, Any?>.extractAddress(): String {
    val direct = firstString(
        "address",
        "fullAddress",
        "full_address",
        "locationAddress",
        "location_address",
        "streetAddress",
        "street_address",
        "addressLine1",
        "address_line_1",
        "street",
        "landmark"
    )
    val cityParts = listOf(
        firstString("area", "locality", "subLocality"),
        firstString("city", "town", "district"),
        firstString("state"),
        firstString("pincode", "pinCode", "pin_code", "postalCode", "zip")
    ).filter { it.isNotBlank() }.distinct()

    if (direct.isNotBlank()) {
        val extraCity = cityParts.firstOrNull { part -> !direct.contains(part, ignoreCase = true) }
        return if (extraCity != null) "$direct, $extraCity" else direct
    }

    val rawAddressObj = this["address"] ?: this["location"]
    if (rawAddressObj is String && rawAddressObj.isNotBlank()) return rawAddressObj.trim()
    if (rawAddressObj is Map<*, *>) {
        val locMap = rawAddressObj.entries.associate { (k, v) -> k.toString() to v }
        val formatted = locMap.firstString(
            "formattedAddress",
            "formatted_address",
            "fullAddress",
            "address",
            "line1",
            "street",
            "area",
            "city"
        )
        if (formatted.isNotBlank()) return formatted
    }

    return cityParts.joinToString(", ")
}

private fun parseTestItem(
    ownerId: String,
    index: Int,
    item: Any?,
    fallbackKeyId: String? = null
): DiagnosticTest? {
    return when (item) {
        is Map<*, *> -> {
            val rawMap = item.entries.associate { (k, v) -> k.toString() to v }
            val testMap = rawMap.flattenNestedInfoMaps()
            if (testMap.isDeletedOrRejected()) return null
            val testName = testMap.firstString(
                "name",
                "testName",
                "test_name",
                "labTestName",
                "lab_test_name",
                "diagnosticTestName",
                "diagnostic_test_name",
                "packageName",
                "package_name",
                "serviceName",
                "service_name",
                "title",
                "label"
            )
            if (testName.isBlank()) return null
            DiagnosticTest(
                id = testMap.firstString(
                    "id",
                    "testId",
                    "test_id",
                    "code",
                    default = fallbackKeyId?.takeIf { it.isNotBlank() } ?: "${ownerId}_test_$index"
                ),
                name = testName,
                category = testMap.firstString(
                    "category",
                    "testCategory",
                    "test_category",
                    "type",
                    "department",
                    "section",
                    default = "DIAGNOSTIC"
                ).uppercase(),
                sampleType = testMap.firstString(
                    "sampleType",
                    "sample_type",
                    "sample",
                    "specimen",
                    "specimenType",
                    "specimen_type"
                ),
                turnaroundTime = testMap.firstString(
                    "turnaroundTime",
                    "turnaround_time",
                    "reportTime",
                    "report_time",
                    "reportDeliveryTime",
                    "report_delivery_time",
                    "tat",
                    "duration"
                ),
                preparationSummary = testMap.firstString(
                    "preparationSummary",
                    "preparation_summary",
                    "preparation",
                    "prep",
                    "instructions",
                    "fastingInstructions",
                    "fasting_instructions",
                    "fasting",
                    "description"
                ),
                price = testMap.firstDouble(
                    "price",
                    "cost",
                    "fee",
                    "rate",
                    "mrp",
                    "amount",
                    "charges",
                    "discountedPrice",
                    "discounted_price",
                    "offerPrice",
                    "offer_price",
                    "testPrice",
                    "test_price",
                    default = 0.0
                )
            )
        }
        is String -> {
            val trimmed = item.trim()
            if (trimmed.isBlank()) return null
            DiagnosticTest(
                id = fallbackKeyId?.takeIf { it.isNotBlank() } ?: "${ownerId}_test_$index",
                name = trimmed,
                category = "DIAGNOSTIC"
            )
        }
        else -> null
    }
}

internal fun Map<String, Any?>.extractEmbeddedDiagnosticTests(ownerId: String): List<DiagnosticTest> {
    val candidateKeys = listOf(
        "testsOffered",
        "tests_offered",
        "offeredTests",
        "offered_tests",
        "labTests",
        "lab_tests",
        "diagnosticTests",
        "diagnostic_tests",
        "diagnostic_test_catalog",
        "diagnosticTestCatalog",
        "availableTests",
        "available_tests",
        "pathologyTests",
        "pathology_tests",
        "tests",
        "testList",
        "test_list",
        "testCatalog",
        "test_catalog",
        "labTestCatalog",
        "lab_test_catalog",
        "testPackages",
        "test_packages",
        "healthPackages",
        "health_packages",
        "packages"
    )
    val collected = mutableListOf<DiagnosticTest>()
    for (key in candidateKeys) {
        val raw = this[key] ?: continue
        when (raw) {
            is List<*> -> {
                raw.forEachIndexed { idx, item ->
                    parseTestItem(ownerId, collected.size + idx, item)?.let { collected.add(it) }
                }
            }
            is Map<*, *> -> {
                raw.entries.forEachIndexed { idx, (k, v) ->
                    parseTestItem(ownerId, collected.size + idx, v, fallbackKeyId = k?.toString())
                        ?.let { collected.add(it) }
                }
            }
            is String -> {
                raw.split(",", "|", "•", ";")
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .forEachIndexed { idx, name ->
                        parseTestItem(ownerId, collected.size + idx, name)?.let { collected.add(it) }
                    }
            }
        }
    }
    return collected.distinctBy { it.name.trim().lowercase() }
}

internal fun DocumentSnapshot.toSpecialistSafe(): Specialist? {
    val rawData = data ?: return null
    val data = rawData.flattenNestedInfoMaps()
    if (data.isDeletedOrRejected()) return null
    val name = data.firstString(
        "name",
        "fullName",
        "full_name",
        "doctorName",
        "doctor_name",
        "displayName",
        "display_name",
        "specialistName",
        "specialist_name"
    )
    if (name.isBlank()) return null
    val (lat, lng) = data.extractLatLng()
    return Specialist(
        id = id,
        name = name,
        title = data.firstString("title", "designation", "roleTitle"),
        specialty = data.firstString("specialty", "specialization", "speciality", "department", "category"),
        experienceYears = data.firstInt("experienceYears", "experience_years", "experience", "yearsOfExperience", "years_of_experience", default = 0),
        rating = data.firstDouble("rating", "averageRating", "avgRating", default = 0.0),
        reviewCount = data.firstInt("reviewCount", "review_count", "reviewsCount", "totalReviews", default = 0),
        clinicHospital = data.firstString(
            "clinicHospital",
            "clinic_hospital",
            "hospitalName",
            "hospital_name",
            "hospital",
            "clinic",
            "facilityName",
            "facility_name",
            "organizationName",
            "organization_name"
        ),
        hospitalId = data.firstString("hospitalId", "hospital_id", "facilityId", "facility_id", "organizationId", "organization_id"),
        address = data.extractAddress(),
        fee = data.firstDouble("fee", "consultationFee", "consultation_fee", "fees", "opdFee", "opd_fee", "price", default = 0.0),
        nextAvailableSlot = data.firstString("nextAvailableSlot", "next_available_slot", "nextSlot", "availability", "timings"),
        bio = data.firstString("bio", "about", "description", "summary"),
        qualifications = data.firstString("qualifications", "qualification", "degree", "degrees", "education"),
        languages = data.firstStringList("languages", "languagesSpoken", "languages_spoken"),
        offersVideoConsult = data.firstBoolean("offersVideoConsult", "offers_video_consult", "videoConsult", "video_consult", "supportsVideo", "teleconsultation", default = false),
        availableDays = data.firstStringList("availableDays", "available_days", "days", "workingDays", "working_days"),
        timeSlots = data.firstStringList("timeSlots", "time_slots", "slots", "availableSlots", "available_slots"),
        latitude = lat,
        longitude = lng
    )
}

private fun isDiagnosticTypeString(rawType: String): Boolean {
    return rawType.contains("diag", ignoreCase = true) ||
        rawType.contains("lab", ignoreCase = true) ||
        rawType.contains("path", ignoreCase = true) ||
        rawType.contains("scan", ignoreCase = true) ||
        rawType.contains("imaging", ignoreCase = true) ||
        rawType.contains("radiol", ignoreCase = true)
}

private fun isHospitalOrClinicTypeString(rawType: String): Boolean {
    return rawType.contains("hosp", ignoreCase = true) ||
        rawType.contains("clinic", ignoreCase = true) ||
        rawType.contains("medical", ignoreCase = true) ||
        rawType.contains("nursing", ignoreCase = true) ||
        rawType.contains("health", ignoreCase = true) ||
        rawType.contains("care", ignoreCase = true) ||
        rawType.contains("trauma", ignoreCase = true) ||
        rawType.contains("polyclinic", ignoreCase = true) ||
        rawType.contains("facility", ignoreCase = true)
}

internal fun DocumentSnapshot.toNearbyFacilitySafe(
    defaultFacilityType: String = "HOSPITAL",
    requireMedicalTypeHint: Boolean = false
): NearbyFacility? {
    val rawData = data ?: return null
    val data = rawData.flattenNestedInfoMaps()
    if (data.isDeletedOrRejected()) return null
    val name = data.firstString(
        "name",
        "hospitalName",
        "hospital_name",
        "facilityName",
        "facility_name",
        "clinicName",
        "clinic_name",
        "centerName",
        "center_name",
        "centreName",
        "centre_name",
        "organizationName",
        "organization_name",
        "institutionName",
        "institution_name",
        "providerName",
        "provider_name",
        "businessName",
        "business_name",
        "registeredName",
        "registered_name",
        "legalName",
        "legal_name",
        "entityName",
        "entity_name",
        "labName",
        "lab_name",
        "diagnosticName",
        "diagnostic_name",
        "diagnosticCenterName",
        "diagnostic_center_name",
        "diagnosticCentreName",
        "diagnostic_centre_name",
        "title",
        "displayName",
        "display_name"
    )
    if (name.isBlank()) return null

    val rawType = data.firstString(
        "facilityType",
        "facility_type",
        "providerType",
        "provider_type",
        "organizationType",
        "organization_type",
        "entityType",
        "entity_type",
        "type",
        "category",
        "kind",
        "role",
        default = defaultFacilityType
    )

    if (requireMedicalTypeHint) {
        if (rawType.contains("doctor", ignoreCase = true) ||
            rawType.contains("patient", ignoreCase = true) ||
            rawType.contains("ambulance", ignoreCase = true) ||
            rawType.contains("admin", ignoreCase = true) ||
            rawType.contains("insur", ignoreCase = true)
        ) {
            return null
        }
        val hasFacilityHint = isHospitalOrClinicTypeString(rawType) ||
            isDiagnosticTypeString(rawType) ||
            data.containsKey("hospitalName") ||
            data.containsKey("hospital_name") ||
            data.containsKey("facilityName") ||
            data.containsKey("labName") ||
            data.containsKey("beds") ||
            data.containsKey("bedCount") ||
            data.containsKey("departments")
        if (!hasFacilityHint) return null
    }

    val normalizedType = if (isDiagnosticTypeString(rawType)) "DIAGNOSTIC_CENTER" else "HOSPITAL"
    val (lat, lng) = data.extractLatLng()
    val embeddedTestNames = data.extractEmbeddedDiagnosticTests(id).map { it.name }.take(4)
    val depts = data.firstStringList("departments", "specialties", "specialities", "services", "capabilities", "facilitiesOffered", "facilities_offered")
        .ifEmpty { embeddedTestNames }
    return NearbyFacility(
        id = id,
        name = name,
        facilityType = normalizedType,
        address = data.extractAddress(),
        distanceKm = data.firstDouble("distanceKm", "distance_km", "distance", default = 0.0),
        rating = data.firstDouble("rating", "averageRating", "avgRating", default = 0.0),
        reviewCount = data.firstInt("reviewCount", "review_count", "reviewsCount", "totalReviews", default = 0),
        isOpen24x7 = data.firstBoolean("isOpen24x7", "is_open_24x7", "open24x7", "open_24x7", "is24x7", "open24Hours", "open_24_hours", "is_24x7", default = false),
        hasEmergencyUnit = data.firstBoolean("hasEmergencyUnit", "has_emergency_unit", "hasEmergency", "has_emergency", "emergency", "emergencyUnit", "emergencyAvailable", "emergency_available", "hasCasualty", default = false),
        providesHomeCollection = data.firstBoolean("providesHomeCollection", "provides_home_collection", "homeCollection", "home_collection", "homeSampleCollection", "home_sample_collection", "homePickup", "home_pickup", default = false),
        departments = depts,
        waitTimeMinutes = data.firstInt("waitTimeMinutes", "wait_time_minutes", "waitTime", "erWaitMinutes", default = 0),
        phone = data.firstString("phone", "phoneNumber", "phone_number", "contactPhone", "contact_phone", "contactNumber", "contact_number", "mobile", "helpline", "emergencyPhone", "emergency_phone"),
        accreditation = data.firstString("accreditation", "certification", "registrationNumber", "registration_number", "licenseNumber", "license_number"),
        acceptsCashlessInsurance = data.firstBoolean("acceptsCashlessInsurance", "accepts_cashless_insurance", "cashlessInsurance", "cashless_insurance", "cashless", "acceptsInsurance", default = false),
        latitude = lat,
        longitude = lng
    )
}

internal fun DocumentSnapshot.toDiagnosticCenterSafe(): DiagnosticCenter? {
    val rawData = data ?: return null
    val data = rawData.flattenNestedInfoMaps()
    if (data.isDeletedOrRejected()) return null
    val name = data.firstString(
        "name",
        "centerName",
        "center_name",
        "centreName",
        "centre_name",
        "labName",
        "lab_name",
        "diagnosticName",
        "diagnostic_name",
        "diagnosticCenterName",
        "diagnostic_center_name",
        "diagnosticCentreName",
        "diagnostic_centre_name",
        "diagnosticLabName",
        "diagnostic_lab_name",
        "facilityName",
        "facility_name",
        "hospitalName",
        "hospital_name",
        "organizationName",
        "organization_name",
        "providerName",
        "provider_name",
        "businessName",
        "business_name",
        "registeredName",
        "registered_name",
        "title",
        "displayName",
        "display_name"
    )
    if (name.isBlank()) return null
    val (lat, lng) = data.extractLatLng()
    val parsedTests = data.extractEmbeddedDiagnosticTests(id)

    return DiagnosticCenter(
        id = id,
        name = name,
        address = data.extractAddress(),
        distanceKm = data.firstDouble("distanceKm", "distance_km", "distance", default = 0.0),
        rating = data.firstDouble("rating", "averageRating", "avgRating", default = 0.0),
        providesHomeCollection = data.firstBoolean(
            "providesHomeCollection",
            "provides_home_collection",
            "homeCollection",
            "home_collection",
            "homeSampleCollection",
            "home_sample_collection",
            "homePickup",
            "home_pickup",
            default = false
        ),
        accreditation = data.firstString("accreditation", "certification", "nablAccreditation", "registrationNumber"),
        operatingHours = data.firstString("operatingHours", "operating_hours", "openingHours", "opening_hours", "timings", "workingHours", "working_hours", "hours"),
        testsOffered = parsedTests,
        latitude = lat,
        longitude = lng
    )
}

/**
 * Extracts a [DiagnosticCenter] view from a hospital/facility/provider document when that document
 * is marked as a diagnostic lab/centre OR embeds diagnostic tests directly.
 */
internal fun DocumentSnapshot.toFacilityDiagnosticCenterIfApplicable(): DiagnosticCenter? {
    val rawData = data ?: return null
    val data = rawData.flattenNestedInfoMaps()
    if (data.isDeletedOrRejected()) return null
    val rawType = data.firstString(
        "facilityType",
        "facility_type",
        "providerType",
        "provider_type",
        "organizationType",
        "organization_type",
        "type",
        "category",
        "kind"
    )
    val embeddedTests = data.extractEmbeddedDiagnosticTests(id)
    val isDiagType = isDiagnosticTypeString(rawType)
    if (!isDiagType && embeddedTests.isEmpty()) return null
    return toDiagnosticCenterSafe()
}

internal fun DocumentSnapshot.toStandaloneLabTestSafe(): BackendLinkedLabTest? {
    val rawData = data ?: return null
    val data = rawData.flattenNestedInfoMaps()
    if (data.isDeletedOrRejected()) return null
    val test = parseTestItem(ownerId = id, index = 0, item = data, fallbackKeyId = id) ?: return null
    val parentDocId = reference.parent.parent?.id.orEmpty()
    val singleCenterId = data.firstString(
        "centerId",
        "center_id",
        "centreId",
        "centre_id",
        "diagnosticCenterId",
        "diagnostic_center_id",
        "diagnosticCentreId",
        "diagnostic_centre_id",
        "labId",
        "lab_id",
        "diagnosticLabId",
        "diagnostic_lab_id",
        "facilityId",
        "facility_id",
        "hospitalId",
        "hospital_id",
        "providerId",
        "provider_id",
        "organizationId",
        "organization_id",
        "partnerId",
        "partner_id",
        "ownerId",
        "owner_id"
    )
    val multiCenterIds = data.firstStringList(
        "centerIds",
        "center_ids",
        "centreIds",
        "centre_ids",
        "labIds",
        "lab_ids",
        "diagnosticCenterIds",
        "diagnosticCentreIds",
        "facilityIds",
        "hospitalIds",
        "providerIds"
    )
    val allIds = (listOf(parentDocId, singleCenterId) + multiCenterIds)
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
    val centerName = data.firstString(
        "centerName",
        "center_name",
        "centreName",
        "centre_name",
        "diagnosticCenterName",
        "diagnostic_center_name",
        "diagnosticCentreName",
        "diagnostic_centre_name",
        "labName",
        "lab_name",
        "diagnosticLabName",
        "diagnostic_lab_name",
        "facilityName",
        "facility_name",
        "hospitalName",
        "hospital_name",
        "providerName",
        "provider_name",
        "organizationName",
        "organization_name",
        "partnerName",
        "partner_name"
    )
    return BackendLinkedLabTest(
        test = test,
        parentDocId = parentDocId,
        centerIds = allIds,
        centerName = centerName
    )
}

internal fun DocumentSnapshot.toAmbulanceServiceSafe(): AmbulanceService? {
    val rawData = data ?: return null
    val data = rawData.flattenNestedInfoMaps()
    if (data.isDeletedOrRejected()) return null
    val rawName = data.firstString("name", "serviceName", "service_name", "title", "providerName", "operatorName")
    val vehicleNumber = data.firstString("vehicleNumber", "vehicle_number", "registrationNumber", "registration_number", "vehicleNo", "plateNumber")
    val hospitalName = data.firstString("hospitalName", "hospital_name", "hospital", "clinicHospital", "affiliatedHospital")
    if (rawName.isBlank() && vehicleNumber.isBlank() && hospitalName.isBlank()) return null

    val rawType = data.firstString("serviceType", "service_type", "ambulanceType", "ambulance_type", "type", "category", default = "BASIC_LIFE_SUPPORT")
    val normalizedType = when {
        rawType.contains("cardiac", ignoreCase = true) ||
            rawType.contains("icu", ignoreCase = true) ||
            rawType.contains("acls", ignoreCase = true) ||
            rawType.contains("als", ignoreCase = true) ||
            rawType.contains("advanced", ignoreCase = true) -> "ADVANCED_CARDIAC"
        rawType.contains("transport", ignoreCase = true) -> "PATIENT_TRANSPORT"
        else -> "BASIC_LIFE_SUPPORT"
    }
    val (lat, lng) = data.extractLatLng()
    val chargeText = data.firstString("chargeLabel", "charge_label", "pricing", "fareLabel").ifBlank {
        val numericCharge = data.firstDouble("charge", "price", "fee", "baseFare", default = -1.0)
        when {
            numericCharge == 0.0 -> "Free (Govt. 108)"
            numericCharge > 0.0 -> "₹${numericCharge.toInt()}"
            else -> ""
        }
    }
    val displayName = rawName.ifBlank {
        hospitalName.ifBlank {
            if (normalizedType == "ADVANCED_CARDIAC") "ICU / Cardiac Ambulance" else "Medical Ambulance"
        }
    }

    return AmbulanceService(
        id = id,
        name = displayName,
        serviceType = normalizedType,
        vehicleNumber = vehicleNumber,
        driverName = data.firstString("driverName", "driver_name", "responderName", "operatorName", "contactName"),
        driverPhone = data.firstString("driverPhone", "driver_phone", "phone", "phoneNumber", "phone_number", "contactPhone", "helpline"),
        hospitalName = hospitalName,
        baseLocation = data.firstString("baseLocation", "base_location", "address", "locationAddress", "area", "station"),
        equipmentSummary = data.firstString("equipmentSummary", "equipment_summary", "equipment", "facilities", "description").ifBlank {
            data.firstStringList("equipmentList", "features").joinToString(" • ")
        },
        estimatedResponseMinutes = data.firstInt("estimatedResponseMinutes", "estimated_response_minutes", "etaMinutes", "eta_minutes", "responseTimeMinutes", "eta", default = 0),
        available = data.firstBoolean("available", "isAvailable", "is_available", "active", default = true),
        open24x7 = data.firstBoolean("open24x7", "open_24x7", "is24x7", "isOpen24x7", default = true),
        chargeLabel = chargeText,
        distanceKm = data.firstDouble("distanceKm", "distance_km", "distance", default = 0.0),
        latitude = lat,
        longitude = lng
    )
}

internal fun DocumentSnapshot.toHomeCareServiceSafe(): HomeCareService? {
    val rawData = data ?: return null
    val data = rawData.flattenNestedInfoMaps()
    if (data.isDeletedOrRejected()) return null
    val title = data.firstString("title", "name", "serviceName", "service_name")
    if (title.isBlank()) return null
    return HomeCareService(
        id = id,
        title = title,
        category = data.firstString("category", default = "NURSING").uppercase(),
        duration = data.firstString("duration", "sessionDuration", "session_duration"),
        description = data.firstString("description", "summary"),
        price = data.firstDouble("price", "fee", "cost", default = 0.0),
        providerTeam = data.firstString("providerTeam", "provider_team", "provider", "hospitalName")
    )
}

internal fun DocumentSnapshot.toInsurancePartnerSafe(): InsurancePartner? {
    val rawData = data ?: return null
    val data = rawData.flattenNestedInfoMaps()
    if (data.isDeletedOrRejected()) return null
    val name = data.firstString("name", "insurerName", "insurer_name", "providerName")
    if (name.isBlank()) return null
    return InsurancePartner(
        id = id,
        name = name,
        tagline = data.firstString("tagline", "subtitle"),
        featuredPlan = data.firstString("featuredPlan", "featured_plan", "planName"),
        startingAnnualPremium = data.firstInt("startingAnnualPremium", "starting_annual_premium", "annualPremium", "premium", default = 0),
        coverRange = data.firstString("coverRange", "cover_range", "coverage"),
        cashlessHospitalsLabel = data.firstString("cashlessHospitalsLabel", "networkHospitals"),
        claimSettlementRatio = data.firstString("claimSettlementRatio", "settlementRatio"),
        highlights = data.firstStringList("highlights", "benefits", "features"),
        isGovtScheme = data.firstBoolean("isGovtScheme", "is_govt_scheme", "govtScheme", default = false),
        advisorName = data.firstString("advisorName", "contactName"),
        advisorPhone = data.firstString("advisorPhone", "phone", "contactPhone")
    )
}

internal fun DocumentSnapshot.toProcedureGuideSafe(): ProcedureGuide? {
    val rawData = data ?: return null
    val data = rawData.flattenNestedInfoMaps()
    if (data.isDeletedOrRejected()) return null
    val title = data.firstString("title", "name")
    if (title.isBlank()) return null
    val rawChecklist = (data["preparationChecklist"] as? List<*>) ?: emptyList<Any?>()
    val checklist = rawChecklist.mapIndexedNotNull { idx, item ->
        when (item) {
            is Map<*, *> -> {
                val map = item.entries.associate { (k, v) -> k.toString() to v }
                val stepTitle = map.firstString("title", "name")
                if (stepTitle.isBlank()) return@mapIndexedNotNull null
                ProcedureChecklistStep(
                    stepId = map.firstString("stepId", "id", default = "${id}_step_$idx"),
                    title = stepTitle,
                    detail = map.firstString("detail", "description"),
                    timing = map.firstString("timing", "when"),
                    isCompleted = map.firstBoolean("isCompleted", "completed", default = false)
                )
            }
            is String -> {
                val trimmed = item.trim()
                if (trimmed.isBlank()) return@mapIndexedNotNull null
                ProcedureChecklistStep(
                    stepId = "${id}_step_$idx",
                    title = trimmed,
                    detail = "",
                    timing = ""
                )
            }
            else -> null
        }
    }
    return ProcedureGuide(
        id = id,
        title = title,
        category = data.firstString("category", default = "SURGICAL").uppercase(),
        summary = data.firstString("summary", "description"),
        estimatedDuration = data.firstString("estimatedDuration", "duration"),
        anesthesiaType = data.firstString("anesthesiaType", "anesthesia"),
        recoveryDays = data.firstInt("recoveryDays", default = 0),
        preparationChecklist = checklist,
        procedureOverview = data.firstString("procedureOverview", "overview"),
        postCareInstructions = data.firstStringList("postCareInstructions", "postCare"),
        warningRedFlags = data.firstStringList("warningRedFlags", "redFlags")
    )
}

internal fun DocumentSnapshot.toMedicalSpecialtyItemSafe(): MedicalSpecialtyItem? {
    val rawData = data ?: return null
    val data = rawData.flattenNestedInfoMaps()
    if (data.isDeletedOrRejected()) return null
    val name = data.firstString("name", "title", "specialty", "speciality")
    if (name.isBlank()) return null
    return MedicalSpecialtyItem(
        id = id,
        name = name,
        subtitle = data.firstString("subtitle", "description"),
        doctorCount = data.firstInt("doctorCount", "doctor_count", "count", default = 0)
    )
}
