package com.letter.zeropwa.data

/**
 * 将长按拖动后的 id 顺序整理为最终顺序：
 * 仅保留当前仍存在的项，已删除的项会被忽略，未出现在新顺序中的现有项按原有相对顺序追加到末尾。
 */
internal fun mergeReorderedIds(orderedIds: List<Long>, existingIds: List<Long>): List<Long> {
    val existingSet = existingIds.toSet()
    val result = LinkedHashSet<Long>()
    orderedIds.forEach { id ->
        if (id in existingSet) {
            result.add(id)
        }
    }
    existingIds.forEach { id -> result.add(id) }
    return result.toList()
}
