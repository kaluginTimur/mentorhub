/**
 * Outgoing email, an infrastructure module without domain knowledge. Email is enabled when Spring Boot configures a
 * mail sender ({@code spring.mail.host} is set); then {@code mentorhub.mail.from} is required. Depends on no other
 * module.
 */
@NullMarked
package com.mentorhub.mail;

import org.jspecify.annotations.NullMarked;
