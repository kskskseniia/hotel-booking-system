package com.kseniia.hotelbooking.hotel.dto;

public record HotelStatisticsResponse(
        Long hotelId,
        String name,
        String address,
        long roomCount,
        long availableRoomCount,
        long unavailableRoomCount,
        long totalTimesBooked,
        double averageTimesBooked
) {
}
