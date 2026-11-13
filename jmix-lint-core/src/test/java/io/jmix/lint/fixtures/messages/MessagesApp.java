package io.jmix.lint.fixtures.messages;

import io.jmix.core.annotation.MessageSourceBasenames;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MessageSourceBasenames({"io/jmix/lint/fixtures/messages/extra/messages"}) // expect: MissingMessagePropertyFileInspection
public class MessagesApp {
}
