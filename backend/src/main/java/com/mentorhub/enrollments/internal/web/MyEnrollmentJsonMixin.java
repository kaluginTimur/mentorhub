package com.mentorhub.enrollments.internal.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.mentorhub.api.model.MyEnrollment;
import org.springframework.boot.jackson.JacksonMixin;

/**
 * Leaves the end date and the outcome out of the JSON of an active enrollment. They are the only nullable properties
 * of the class, so it holds for the whole class.
 */
@JacksonMixin(MyEnrollment.class)
@JsonInclude(JsonInclude.Include.NON_NULL)
abstract class MyEnrollmentJsonMixin {}
