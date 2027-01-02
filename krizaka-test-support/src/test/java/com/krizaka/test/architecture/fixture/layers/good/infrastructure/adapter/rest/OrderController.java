package com.krizaka.test.architecture.fixture.layers.good.infrastructure.adapter.rest;

import com.krizaka.test.architecture.fixture.layers.good.application.service.OrderService;

public record OrderController(OrderService orders) {}
