package com.kseniia.hotelbooking.booking.dto;

import java.util.List;

public record BookingHistoryResponse(
        List<BookingResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last
) {
}
