package com.dymun.pricealert.notification.entity;

// 알림의 발송 상태
public enum NotificationStatus {
    PENDING, // 보낼 알림으로 기록됨, 아직 메일을 보내지 않았거나 발송에 실패해서 재시도 대기중
    SENT, // 메일 발송 성공
    FAILED, // 최대 시도 횟수를 넘겨서 더 이상 재시도하지 않음
    CANCELED // 발송 전에 찜 삭제나 목표가 변경으로 더 이상 보낼 필요가 없어진 알림
}
