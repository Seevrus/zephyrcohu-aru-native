package com.zephyr.boreal.data.mapper

import com.zephyr.boreal.api.dto.response.LoadConflictResponseDto
import com.zephyr.boreal.api.dto.response.StoreDetailsDataDto
import com.zephyr.boreal.api.dto.response.StoreDetailsExpirationDto
import com.zephyr.boreal.api.dto.response.StoreResponseDataDto
import com.zephyr.boreal.data.local.StoreDetailsEntity
import com.zephyr.boreal.data.local.StoreEntity
import com.zephyr.boreal.domain.model.LoadConflict
import com.zephyr.boreal.domain.model.LoadConflictLine
import com.zephyr.boreal.domain.model.LoadStoreRole
import com.zephyr.boreal.domain.model.Store
import com.zephyr.boreal.domain.model.StoreDetails
import com.zephyr.boreal.domain.model.StoreDetailsExpiration
import java.util.Calendar

fun StoreResponseDataDto.toEntity(): StoreEntity =
  StoreEntity(
    id = id,
    code = code,
    name = name,
    type = type,
    state = state,
    firstAvailableSerialNumber = firstAvailableSerialNumber ?: -1,
    lastAvailableSerialNumber = lastAvailableSerialNumber ?: -1,
    yearCode = yearCode ?: (Calendar.getInstance().get(Calendar.YEAR) % 100),
    owner = owner,
    user = user,
    createdAt = createdAt,
    updatedAt = updatedAt,
  )

fun StoreEntity.toDomain(): Store =
  Store(
    id = id,
    code = code,
    name = name,
    type = type,
    state = state,
    firstAvailableSerialNumber = firstAvailableSerialNumber,
    lastAvailableSerialNumber = lastAvailableSerialNumber,
    yearCode = yearCode,
    owner = owner?.toDomain(),
    user = user?.toDomain(),
    createdAt = createdAt,
    updatedAt = updatedAt,
  )

fun LoadConflictResponseDto.toDomain(): LoadConflict =
  LoadConflict(
    lines =
      lines.map {
        LoadConflictLine(
          expirationId = it.expirationId,
          store = if (it.store == "primary") LoadStoreRole.PRIMARY else LoadStoreRole.DRIVER,
          available = it.available,
          requested = it.requested,
        )
      },
    primaryStore = primaryStore.toDomain(),
    driverStore = driverStore.toDomain(),
  )

fun StoreDetailsExpirationDto.toDomain(): StoreDetailsExpiration =
  StoreDetailsExpiration(
    itemId = itemId,
    articleNumber = articleNumber,
    expirationId = expirationId,
    expiresAt = expiresAt,
    quantity = quantity,
  )

fun StoreDetailsDataDto.toDomain(): StoreDetails =
  StoreDetails(
    id = id,
    name = name,
    code = code,
    type = type,
    state = state,
    firstAvailableSerialNumber = firstAvailableSerialNumber,
    lastAvailableSerialNumber = lastAvailableSerialNumber,
    yearCode = yearCode,
    owner = owner?.toDomain(),
    user = user?.toDomain(),
    createdAt = createdAt,
    updatedAt = updatedAt,
    expirations = expirations.map { it.toDomain() },
  )

fun StoreDetailsDataDto.toEntity(): StoreDetailsEntity =
  StoreDetailsEntity(
    id = id,
    name = name,
    code = code,
    type = type,
    state = state,
    firstAvailableSerialNumber = firstAvailableSerialNumber,
    lastAvailableSerialNumber = lastAvailableSerialNumber,
    yearCode = yearCode,
    owner = owner,
    user = user,
    createdAt = createdAt,
    updatedAt = updatedAt,
    expirations = expirations.map { it.toDomain() },
  )

fun StoreDetailsEntity.toDomain(): StoreDetails =
  StoreDetails(
    id = id,
    name = name,
    code = code,
    type = type,
    state = state,
    firstAvailableSerialNumber = firstAvailableSerialNumber,
    lastAvailableSerialNumber = lastAvailableSerialNumber,
    yearCode = yearCode,
    owner = owner?.toDomain(),
    user = user?.toDomain(),
    createdAt = createdAt,
    updatedAt = updatedAt,
    expirations = expirations,
  )
