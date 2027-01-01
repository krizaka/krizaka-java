package com.krizaka.users.infrastructure.adapter.rest.dto;

/** The account's e-mail, typed again to confirm its erasure. */
public record AdminEraseRequest(String confirmEmail) {}
