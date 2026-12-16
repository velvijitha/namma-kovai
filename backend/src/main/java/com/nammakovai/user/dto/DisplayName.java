package com.nammakovai.user.dto;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.ReportAsSingleViolation;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** The rules for a display name, shared by sign-up and "edit profile". */
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = {})
@NotNull
@Size(min = 2, max = 60)
@Pattern(regexp = "\\P{Cntrl}*")
@ReportAsSingleViolation
public @interface DisplayName {

    String message() default "must have 2 to 60 characters, without line breaks";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
