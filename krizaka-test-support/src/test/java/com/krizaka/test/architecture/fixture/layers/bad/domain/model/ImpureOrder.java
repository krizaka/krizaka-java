package com.krizaka.test.architecture.fixture.layers.bad.domain.model;

import org.springframework.core.env.Environment;

public record ImpureOrder(Environment environment) {}
