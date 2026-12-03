package com.rentify.app.tenant.data.repository

import com.rentify.app.core.data.repository.administrative.AdministrativeUnitsRepository
import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.dto.administrative.AdministrativeProvinceDto
import com.rentify.app.core.network.dto.administrative.AdministrativeWardDto
import com.rentify.app.core.ui.R as CoreUiR
import com.rentify.app.tenant.data.location.TenantLocationResolver
import com.rentify.app.tenant.ui.explore.PopularAreaItem

data class PopularAreasResult(
    val detectedProvince: String?,
    val items: List<PopularAreaItem>,
    val hasLocationAccess: Boolean
)

class PopularAreasProvider(
    private val administrativeUnitsRepository: AdministrativeUnitsRepository,
    private val locationResolver: TenantLocationResolver
) {

    fun hasLocationAccess(): Boolean =
        locationResolver.hasLocationPermission() && locationResolver.isLocationEnabled()

    suspend fun loadPopularAreas(): PopularAreasResult {
        val provincesResult = administrativeUnitsRepository.getProvinces()
        val provinces = (provincesResult as? NetworkResult.Success)?.data?.data.orEmpty()
        val locationAccess = hasLocationAccess()
        if (provinces.isEmpty()) {
            return PopularAreasResult(
                detectedProvince = null,
                items = emptyList(),
                hasLocationAccess = locationAccess
            )
        }

        val detectedRawProvince = if (locationAccess) {
            locationResolver.resolveCurrentProvinceName()
        } else {
            null
        }

        val matchedProvince = detectedRawProvince?.let { raw ->
            val normalizedTarget = TenantLocationResolver.normalizeProvinceName(raw)
            provinces.firstOrNull {
                TenantLocationResolver.normalizeProvinceName(it.name) == normalizedTarget
            }
        }

        if (matchedProvince != null) {
            val wardsResult = administrativeUnitsRepository.getWards(matchedProvince.code)
            val wards = (wardsResult as? NetworkResult.Success)?.data?.data.orEmpty()
            if (wards.isNotEmpty()) {
                val wardItems = wards.take(MAX_POPULAR_AREAS).mapIndexed { index, ward ->
                    ward.toPopularAreaItem(matchedProvince.name, index)
                }
                return PopularAreasResult(
                    detectedProvince = matchedProvince.name,
                    items = wardItems,
                    hasLocationAccess = locationAccess
                )
            }
        }

        val cityItems = selectMajorCities(provinces).take(MAX_POPULAR_AREAS).mapIndexed { index, province ->
            province.toPopularAreaItem(index)
        }
        return PopularAreasResult(
            detectedProvince = null,
            items = cityItems,
            hasLocationAccess = locationAccess
        )
    }

    private fun selectMajorCities(provinces: List<AdministrativeProvinceDto>): List<AdministrativeProvinceDto> {
        val byCode = provinces.associateBy { it.code }
        val prioritized = MAJOR_CITY_CODES.mapNotNull { byCode[it] }
        if (prioritized.size >= MAX_POPULAR_AREAS) return prioritized
        val existingCodes = prioritized.map { it.code }.toSet()
        return prioritized + provinces.filterNot { it.code in existingCodes }
    }

    private fun AdministrativeWardDto.toPopularAreaItem(provinceName: String, index: Int): PopularAreaItem {
        val (typeLabel, shortName) = splitDivisionPrefix(name, divisionType)
        return PopularAreaItem(
            id = "ward_$code",
            name = shortName,
            type = typeLabel,
            provinceName = provinceName,
            wardName = name,
            bgColorRes = AREA_COLORS[index % AREA_COLORS.size]
        )
    }

    private fun AdministrativeProvinceDto.toPopularAreaItem(index: Int): PopularAreaItem {
        val (typeLabel, shortName) = splitDivisionPrefix(name, divisionType)
        return PopularAreaItem(
            id = "province_$code",
            name = shortName,
            type = typeLabel,
            provinceName = name,
            wardName = null,
            bgColorRes = AREA_COLORS[index % AREA_COLORS.size]
        )
    }

    private fun splitDivisionPrefix(fullName: String, divisionType: String?): Pair<String, String> {
        val prefixes = listOf(
            "Thành phố " to "Thành phố",
            "Thị trấn " to "Thị trấn",
            "Thị xã " to "Thị xã",
            "Phường " to "Phường",
            "Tỉnh " to "Tỉnh",
            "Xã " to "Xã"
        )
        for ((prefix, label) in prefixes) {
            if (fullName.startsWith(prefix, ignoreCase = true)) {
                return label to fullName.removePrefix(prefix).trim()
            }
        }
        val fallbackLabel = divisionType
            ?.takeIf { it.isNotBlank() }
            ?.replaceFirstChar { it.uppercase() }
            ?: "Khu vực"
        return fallbackLabel to fullName
    }

    companion object {
        private const val MAX_POPULAR_AREAS = 8
        private val MAJOR_CITY_CODES = listOf("79", "01", "48", "31", "92", "74", "75", "56")
        private val AREA_COLORS = listOf(
            CoreUiR.color.rentify_area_blue
        )
    }
}
