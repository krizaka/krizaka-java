package com.krizaka.test.architecture.fixture.layers.bad.infrastructure.adapter.rest;

import javax.sql.DataSource;

public record SqlController(DataSource source) {}
