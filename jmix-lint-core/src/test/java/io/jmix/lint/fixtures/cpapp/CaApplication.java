package io.jmix.lint.fixtures.cpapp;

import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * The module the classpath rules check. Its classpath holds the cpmodule and cpweb classes as other modules of the
 * build (cpweb is an application module) and the cplib classes as an add-on jar.
 */
@SpringBootApplication
public class CaApplication {
}
