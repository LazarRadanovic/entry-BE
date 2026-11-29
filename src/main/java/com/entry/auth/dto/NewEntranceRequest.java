package com.entry.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * e.g. name = "Ulaz 3", street = "Beogradska", houseNumber = "12", entranceNumber = "3", city = "Beograd".
 * {@code entranceNumber} is optional (buildings with a single entrance).
 */
public record NewEntranceRequest(
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Size(max = 100) String street,
        @NotBlank @Size(max = 20) String houseNumber,
        @Size(max = 10) String entranceNumber,
        @NotBlank @Size(max = 60) String city) {

    /** Shown in the app, e.g. "Beogradska 12, Beograd" (the entrance itself is in {@code name}). */
    public String displayAddress() {
        return street.trim() + " " + houseNumber.trim() + ", " + city.trim();
    }
}
