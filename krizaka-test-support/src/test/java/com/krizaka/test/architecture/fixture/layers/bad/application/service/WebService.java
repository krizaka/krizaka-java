package com.krizaka.test.architecture.fixture.layers.bad.application.service;

import org.springframework.http.ResponseEntity;

public record WebService(ResponseEntity<String> answer) {}
