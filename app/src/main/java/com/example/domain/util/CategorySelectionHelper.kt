package com.example.domain.util

import com.example.data.local.CategoryEntity
import com.example.domain.model.TransactionType

object CategorySelectionHelper {

  fun categoryTypeForTransaction(type: TransactionType): String {
    return if (type == TransactionType.INCOME) "INCOME" else "EXPENSE"
  }

  fun parentCategoriesForType(
    categories: List<CategoryEntity>,
    type: TransactionType,
  ): List<CategoryEntity> {
    val targetType = categoryTypeForTransaction(type)
    return categories
      .filter { it.parentId == null && it.type == targetType && it.isActive }
      .sortedBy { it.sortOrder }
  }

  fun subcategoriesForParent(
    categories: List<CategoryEntity>,
    parentId: String?,
  ): List<CategoryEntity> {
    if (parentId.isNullOrBlank()) return emptyList()
    return categories
      .filter { it.parentId == parentId && it.isActive }
      .sortedBy { it.sortOrder }
  }

  fun resolveSubcategoryForParent(
    categories: List<CategoryEntity>,
    newParentId: String?,
    currentSubcategoryId: String?,
  ): String? {
    if (newParentId.isNullOrBlank() || currentSubcategoryId.isNullOrBlank()) return null
    val child = categories.firstOrNull { it.id == currentSubcategoryId && it.isActive } ?: return null
    return if (child.parentId == newParentId) child.id else null
  }

  fun resolveSelectionForTypeChange(
    categories: List<CategoryEntity>,
    newType: TransactionType,
    currentCategoryId: String?,
    currentSubcategoryId: String?,
  ): Pair<String?, String?> {
    if (newType == TransactionType.TRANSFER) return null to null
    val expectedType = categoryTypeForTransaction(newType)
    val parent = categories.firstOrNull { it.id == currentCategoryId && it.parentId == null && it.isActive }
    if (parent == null || parent.type != expectedType) {
      return null to null
    }
    val validSub = resolveSubcategoryForParent(categories, parent.id, currentSubcategoryId)
    return parent.id to validSub
  }
}
