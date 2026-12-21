package com.dymun.pricealert.email;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.mail.autoconfigure.MailSenderAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.io.support.ResourcePropertySource;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

class MailTimeoutTest {

    @Test
    void 메일_발송기에_연결_읽기_쓰기_타임아웃이_적용된다() throws IOException {
        var settings = new ResourcePropertySource("classpath:application.properties");
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MailSenderAutoConfiguration.class))
                .withInitializer(context -> context.getEnvironment().getPropertySources().addLast(settings))
                .withPropertyValues("spring.mail.username=test@example.com", "spring.mail.password=test")
                .run(context -> {
                    var sender = context.getBean(JavaMailSenderImpl.class);
                    assertThat(sender.getSession().getProperties())
                            .containsEntry("mail.smtp.connectiontimeout", "5000")
                            .containsEntry("mail.smtp.timeout", "5000")
                            .containsEntry("mail.smtp.writetimeout", "5000");
                });
    }
}
