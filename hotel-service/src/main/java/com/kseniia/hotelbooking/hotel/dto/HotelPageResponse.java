package com.kseniia.hotelbooking.hotel.dto;

import java.util.List;

public record HotelPageResponse(
        List<HotelResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last
) {
}
