package com.krizaka.test.architecture.fixture.layers.bad.application.service;

import org.springframework.jdbc.core.JdbcTemplate;

public record SqlService(JdbcTemplate jdbc) {}
