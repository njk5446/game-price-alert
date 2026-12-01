package com.dymun.pricealert.notification;

import com.dymun.pricealert.game.Game;
import com.dymun.pricealert.user.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

// 알림 발송 기록을 저장: 배치가 목표가 도달을 확인하고 알림을 보낼 때 기록 남김
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final Notifier notifier; // 어떤 채널로 보내는지는 구현체(EmailNotifier 등)가 결정

    public void saveNotification(User user, Game game, Integer priceAtNotification) {
        Notification notification = new Notification(user, game, priceAtNotification);
        notificationRepository.save(notification);

        String subject = "[가격 알림] " + game.getTitle() + " 목표가 도달";
        String text = game.getTitle() + "이(가) " + priceAtNotification + "원으로 떨어졌어요. 지금 확인해보세요!";
        notifier.send(user.getEmail(), subject, text);
    }
}
