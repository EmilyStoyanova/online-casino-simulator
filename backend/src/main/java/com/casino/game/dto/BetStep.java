package com.casino.game.dto;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import com.casino.game.service.BlackjackService;
import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

/** A blackjack bet is a multiple of {@link BlackjackService#BET_STEP} (contract {@code BlackjackStartRequest.bet}). */
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = BetStep.Validator.class)
@interface BetStep {

    String message() default "must be a multiple of 10";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<BetStep, Long> {

        @Override
        public boolean isValid(Long bet, ConstraintValidatorContext context) {
            return bet == null || bet % BlackjackService.BET_STEP == 0;
        }
    }
}
