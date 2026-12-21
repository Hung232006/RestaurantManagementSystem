package com.example.restaurantmanagementsystem.payment.dto;

import java.util.List;

public record VnPayCreateRequest(List<String> orderIds) {
}
