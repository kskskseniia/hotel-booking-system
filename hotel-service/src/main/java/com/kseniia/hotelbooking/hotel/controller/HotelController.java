package com.kseniia.hotelbooking.hotel.controller;

import com.kseniia.hotelbooking.hotel.dto.CreateHotelRequest;
import com.kseniia.hotelbooking.hotel.dto.HotelPageResponse;
import com.kseniia.hotelbooking.hotel.dto.HotelResponse;
import com.kseniia.hotelbooking.hotel.dto.HotelStatisticsResponse;
import com.kseniia.hotelbooking.hotel.dto.UpdateHotelRequest;
import com.kseniia.hotelbooking.hotel.service.HotelService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.springframework.http.HttpStatus.BAD_REQUEST;

@RestController
@RequestMapping("/api/hotels")
public class HotelController {

    private final HotelService hotelService;

    public HotelController(HotelService hotelService) {
        this.hotelService = hotelService;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(
            summary = "Создание отеля",
            description = "Добавляет новый отель. Доступно только администратору."
    )
    public ResponseEntity<HotelResponse> createHotel(@Valid @RequestBody CreateHotelRequest request) {
        HotelResponse hotel = hotelService.createHotel(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(hotel);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    @Operation(
            summary = "Список отелей",
            description = "Возвращает страницу зарегистрированных отелей пользователю или администратору. Сортировка: id ASC.",
            responses = @ApiResponse(
                    responseCode = "200",
                    description = "Hotel page",
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = HotelPageResponse.class)
                    )
            )
    )
    public HotelPageResponse getHotels(
            @Parameter(
                    description = "Zero-based page index",
                    schema = @Schema(defaultValue = "0", minimum = "0")
            )
            @RequestParam(defaultValue = "0") int page,
            @Parameter(
                    description = "Number of hotels per page",
                    schema = @Schema(defaultValue = "20", minimum = "1", maximum = "100")
            )
            @RequestParam(defaultValue = "20") int size
    ) {
        if (page < 0) {
            throw new ResponseStatusException(BAD_REQUEST, "Page must be greater than or equal to 0");
        }
        if (size < 1 || size > 100) {
            throw new ResponseStatusException(BAD_REQUEST, "Size must be between 1 and 100");
        }
        return hotelService.getHotels(PageRequest.of(page, size, Sort.by("id").ascending()));
    }

    @GetMapping("/statistics")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(
            summary = "Статистика загрузки отелей",
            description = "Возвращает администратору отели с агрегированными показателями загрузки их номеров."
    )
    public List<HotelStatisticsResponse> getHotelStatistics(
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String address,
            @RequestParam(defaultValue = "desc") String sort
    ) {
        return hotelService.getStatistics(name, address, sort);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(
            summary = "Обновление отеля",
            description = "Полностью заменяет название и адрес отеля. Доступно только администратору."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Отель обновлён"),
            @ApiResponse(responseCode = "404", description = "Отель не найден")
    })
    public HotelResponse updateHotel(
            @PathVariable Long id,
            @Valid @RequestBody UpdateHotelRequest request
    ) {
        return hotelService.updateHotel(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(
            summary = "Удаление отеля",
            description = "Удаляет отель без номеров. Доступно только администратору."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Отель удалён"),
            @ApiResponse(responseCode = "404", description = "Отель не найден"),
            @ApiResponse(responseCode = "409", description = "В отеле ещё есть номера")
    })
    public void deleteHotel(@PathVariable Long id) {
        hotelService.deleteHotel(id);
    }
}
