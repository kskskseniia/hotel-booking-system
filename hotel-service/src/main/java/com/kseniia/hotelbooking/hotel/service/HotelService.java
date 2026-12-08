package com.kseniia.hotelbooking.hotel.service;

import com.kseniia.hotelbooking.hotel.dto.CreateHotelRequest;
import com.kseniia.hotelbooking.hotel.dto.HotelPageResponse;
import com.kseniia.hotelbooking.hotel.dto.HotelResponse;
import com.kseniia.hotelbooking.hotel.dto.HotelStatisticsResponse;
import com.kseniia.hotelbooking.hotel.dto.UpdateHotelRequest;
import com.kseniia.hotelbooking.hotel.entity.Hotel;
import com.kseniia.hotelbooking.hotel.entity.Room;
import com.kseniia.hotelbooking.hotel.repository.HotelRepository;
import com.kseniia.hotelbooking.hotel.repository.RoomRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@Service
public class HotelService {

    private final HotelRepository hotelRepository;
    private final RoomRepository roomRepository;

    public HotelService(HotelRepository hotelRepository, RoomRepository roomRepository) {
        this.hotelRepository = hotelRepository;
        this.roomRepository = roomRepository;
    }

    @Transactional
    public HotelResponse createHotel(CreateHotelRequest request) {
        Hotel hotel = hotelRepository.save(new Hotel(request.name(), request.address()));
        return toResponse(hotel);
    }

    @Transactional(readOnly = true)
    public HotelPageResponse getHotels(Pageable pageable) {
        Page<Hotel> hotels = hotelRepository.findAll(pageable);
        List<HotelResponse> content = hotels.getContent().stream()
                .map(HotelService::toResponse)
                .toList();
        return new HotelPageResponse(
                content,
                hotels.getNumber(),
                hotels.getSize(),
                hotels.getTotalElements(),
                hotels.getTotalPages(),
                hotels.isFirst(),
                hotels.isLast()
        );
    }

    @Transactional(readOnly = true)
    public List<HotelStatisticsResponse> getStatistics(String name, String address, String sort) {
        if (!"asc".equalsIgnoreCase(sort) && !"desc".equalsIgnoreCase(sort)) {
            throw new ResponseStatusException(BAD_REQUEST, "Sort must be 'asc' or 'desc'");
        }
        Map<Long, List<Room>> roomsByHotel = roomRepository.findAll().stream()
                .collect(Collectors.groupingBy(room -> room.getHotel().getId()));
        Comparator<HotelStatisticsResponse> comparator = Comparator
                .comparingLong(HotelStatisticsResponse::totalTimesBooked)
                .thenComparing(HotelStatisticsResponse::hotelId);
        if (!"asc".equalsIgnoreCase(sort)) {
            comparator = Comparator.comparingLong(HotelStatisticsResponse::totalTimesBooked)
                    .reversed()
                    .thenComparing(HotelStatisticsResponse::hotelId);
        }
        return hotelRepository.findAll().stream()
                .filter(hotel -> containsIgnoreCase(hotel.getName(), name))
                .filter(hotel -> containsIgnoreCase(hotel.getAddress(), address))
                .map(hotel -> toStatistics(hotel, roomsByHotel.getOrDefault(hotel.getId(), List.of())))
                .sorted(comparator)
                .toList();
    }

    @Transactional
    public HotelResponse updateHotel(Long hotelId, UpdateHotelRequest request) {
        Hotel hotel = hotelRepository.findByIdForUpdate(hotelId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Hotel not found"));
        hotel.update(request.name(), request.address());
        return toResponse(hotel);
    }

    @Transactional
    public void deleteHotel(Long hotelId) {
        Hotel hotel = hotelRepository.findByIdForUpdate(hotelId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Hotel not found"));
        if (roomRepository.existsByHotelId(hotelId)) {
            throw new ResponseStatusException(CONFLICT, "Hotel still has rooms");
        }
        hotelRepository.delete(hotel);
    }

    private static HotelResponse toResponse(Hotel hotel) {
        return new HotelResponse(hotel.getId(), hotel.getName(), hotel.getAddress());
    }

    private static HotelStatisticsResponse toStatistics(Hotel hotel, List<Room> rooms) {
        long availableRoomCount = rooms.stream().filter(Room::isAvailable).count();
        long totalTimesBooked = rooms.stream().mapToLong(Room::getTimesBooked).sum();
        double averageTimesBooked = rooms.isEmpty() ? 0.0 : (double) totalTimesBooked / rooms.size();
        return new HotelStatisticsResponse(
                hotel.getId(),
                hotel.getName(),
                hotel.getAddress(),
                rooms.size(),
                availableRoomCount,
                rooms.size() - availableRoomCount,
                totalTimesBooked,
                averageTimesBooked
        );
    }

    private static boolean containsIgnoreCase(String value, String filter) {
        return filter == null || value.toLowerCase(Locale.ROOT).contains(filter.toLowerCase(Locale.ROOT));
    }
}
