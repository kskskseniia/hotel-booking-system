package com.kseniia.hotelbooking.hotel.dto;

import java.util.List;

public record RoomStatisticsResponse(
        long roomCount,
        long availableRoomCount,
        long unavailableRoomCount,
        long totalTimesBooked,
        double averageTimesBooked,
        List<RoomResponse> rooms
) {
}
