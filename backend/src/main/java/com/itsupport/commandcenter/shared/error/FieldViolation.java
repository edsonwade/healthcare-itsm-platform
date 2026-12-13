package com.itsupport.commandcenter.shared.error;

/**
 * One invalid input in the {@code errors} array of a 400 problem: the field or parameter name
 * and the validation message. The frontend maps it back to the form field.
 */
public record FieldViolation(String field, String message) {
}
