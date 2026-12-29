package com.casino.game.exception;

import com.casino.common.exception.ApiException;
import com.casino.common.exception.ProblemCode;

/** An unknown round, or a round of another player: {@code 404 NOT_FOUND}. */
public class BlackjackRoundNotFoundException extends ApiException {

    public BlackjackRoundNotFoundException() {
        super(ProblemCode.NOT_FOUND);
    }
}
