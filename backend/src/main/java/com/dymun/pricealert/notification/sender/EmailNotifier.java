package com.dymun.pricealert.notification.sender;

import com.dymun.pricealert.email.service.EmailService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

// 이메일로 알림을 보내는 구현체: 실제 발송은 공통 EmailService에 맡기는 얇은 연결부
// 카카오톡 등 다른 채널이 생기면 Notifier를 구현한 클래스를 추가함
@Component
@RequiredArgsConstructor
public class EmailNotifier implements Notifier {

    private final EmailService emailService;

    @Override
    public void send(String to, String subject, String text) {
        emailService.send(to, subject, text);
    }
}
