package com.krizaka.test.architecture.fixture.layers.bad.application.service;

import org.springframework.jdbc.core.simple.JdbcClient;

public record ClientService(JdbcClient jdbc) {}
