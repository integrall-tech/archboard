package tech.integrall.archboard.rest;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marca os controladores da API do ArchBoard. Eles recebem o prefixo {@code archboard.api-path}
 * (RFC-005) e o tratamento de erro em {@code problem+json}, sem afetar os controladores do hospedeiro.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface ArchBoardApi {
}
