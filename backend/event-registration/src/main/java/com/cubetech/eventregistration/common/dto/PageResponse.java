package com.cubetech.eventregistration.common.dto;

import java.util.List;

import org.springframework.data.domain.Page;

public record PageResponse<T>(
		List<T> items,
		int page,
		int size,
		long totalItems,
		int totalPages) {

	public static <T> PageResponse<T> from(Page<T> springPage) {
		return new PageResponse<>(
				springPage.getContent(),
				springPage.getNumber(),
				springPage.getSize(),
				springPage.getTotalElements(),
				Math.max(1, springPage.getTotalPages()));
	}

	public static <T> PageResponse<T> slice(List<T> allItems, int requestedPage, int requestedSize) {
		int safeSize = Math.max(1, Math.min(requestedSize, 100));
		long totalItems = allItems.size();
		int totalPages = Math.max(1, (int) Math.ceil((double) totalItems / safeSize));
		int safePage = Math.max(0, Math.min(requestedPage, totalPages - 1));
		int fromIndex = safePage * safeSize;
		int toIndex = (int) Math.min(totalItems, fromIndex + safeSize);
		List<T> slice = fromIndex >= totalItems ? List.of() : allItems.subList(fromIndex, toIndex);
		return new PageResponse<>(slice, safePage, safeSize, totalItems, totalPages);
	}
}
