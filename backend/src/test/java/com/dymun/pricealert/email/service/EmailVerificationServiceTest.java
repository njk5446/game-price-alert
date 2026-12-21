package com.dymun.pricealert.email.service;

import com.dymun.pricealert.global.exception.BadRequestException;
import com.dymun.pricealert.global.exception.TooManyRequestsException;
import com.dymun.pricealert.email.entity.EmailVerification;
import com.dymun.pricealert.email.entity.VerificationPurpose;
import com.dymun.pricealert.email.repository.EmailVerificationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSendException;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmailVerificationServiceTest {

    private static final String EMAIL = "a@example.com";
    private static final String CODE = "123456";
    private static final VerificationPurpose PURPOSE = VerificationPurpose.SIGNUP;

    @Mock
    EmailVerificationRepository emailVerificationRepository;

    @Mock
    EmailService emailService;

    @InjectMocks
    EmailVerificationService service;

    // 지정한 시각에 발송된 인증 기록을 만든다 (서비스는 현재 시각으로 판단하므로, 과거 시각으로 만들어 만료나 간격 경과를 흉내 냄)
    private EmailVerification verificationSentAt(LocalDateTime sentAt) {
        return new EmailVerification(EMAIL, PURPOSE, CODE, sentAt, EmailVerificationService.CODE_VALID_FOR);
    }

    // 메일 본문 "인증번호는 [123456] 입니다."에서 번호를 꺼냄
    private String extractCode(String mailText) {
        Matcher matcher = Pattern.compile("\\[(\\d{6})\\]").matcher(mailText);
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    // ===== 인증번호 발송 =====

    @Test
    void 용도가_다르면_같은_이메일이어도_다른_기록으로_찾는다() {
        when(emailVerificationRepository.findByEmailAndPurpose(EMAIL, VerificationPurpose.PASSWORD_RESET)).thenReturn(Optional.empty());

        service.sendCode(EMAIL, VerificationPurpose.PASSWORD_RESET);

        // 가입용 기록은 조회하지도 건드리지도 않고, 재설정용 기록만 새로 저장함
        verify(emailVerificationRepository, never()).findByEmailAndPurpose(EMAIL, VerificationPurpose.SIGNUP);
        ArgumentCaptor<EmailVerification> saved = ArgumentCaptor.forClass(EmailVerification.class);
        verify(emailVerificationRepository).save(saved.capture());
        assertThat(saved.getValue().getPurpose()).isEqualTo(VerificationPurpose.PASSWORD_RESET);
    }

    @Test
    void 처음_요청하면_번호를_저장하고_같은_번호를_메일로_보낸다() {
        when(emailVerificationRepository.findByEmailAndPurpose(EMAIL, PURPOSE)).thenReturn(Optional.empty());

        service.sendCode(EMAIL, PURPOSE);

        ArgumentCaptor<EmailVerification> saved = ArgumentCaptor.forClass(EmailVerification.class);
        verify(emailVerificationRepository).save(saved.capture());
        ArgumentCaptor<String> mailText = ArgumentCaptor.forClass(String.class);
        verify(emailService).send(eq(EMAIL), anyString(), mailText.capture());

        // 메일로 나간 번호와 DB에 저장된 번호가 같아야 사용자가 받은 번호로 인증할 수 있음
        String sentCode = extractCode(mailText.getValue());
        assertThat(sentCode).hasSize(6);
        assertThat(saved.getValue().matches(sentCode)).isTrue();
    }

    @Test
    void 이메일은_정규화해서_조회하고_저장한다() {
        when(emailVerificationRepository.findByEmailAndPurpose(EMAIL, PURPOSE)).thenReturn(Optional.empty());

        service.sendCode("  A@Example.COM ", PURPOSE);

        verify(emailVerificationRepository).findByEmailAndPurpose(EMAIL, PURPOSE);
        verify(emailService).send(eq(EMAIL), anyString(), anyString());
    }

    @Test
    void 재발송_간격_안에_다시_요청하면_거부한다() {
        when(emailVerificationRepository.findByEmailAndPurpose(EMAIL, PURPOSE))
                .thenReturn(Optional.of(verificationSentAt(LocalDateTime.now())));

        assertThatThrownBy(() -> service.sendCode(EMAIL, PURPOSE)).isInstanceOf(TooManyRequestsException.class);

        verifyNoInteractions(emailService);
        verify(emailVerificationRepository, never()).save(any());
    }

    @Test
    void 재발송_간격이_지난_뒤에는_같은_기록을_새_번호로_갱신한다() {
        EmailVerification existing = verificationSentAt(LocalDateTime.now().minusSeconds(31));
        when(emailVerificationRepository.findByEmailAndPurpose(EMAIL, PURPOSE)).thenReturn(Optional.of(existing));

        service.sendCode(EMAIL, PURPOSE);

        ArgumentCaptor<String> mailText = ArgumentCaptor.forClass(String.class);
        verify(emailService).send(eq(EMAIL), anyString(), mailText.capture());
        verify(emailVerificationRepository).save(existing); // 새 행이 아니라 기존 행을 갱신
        assertThat(existing.matches(extractCode(mailText.getValue()))).isTrue();
    }

    @Test
    void 거의_동시에_처음_요청이_겹쳐_저장이_실패하면_메일을_보내지_않는다() {
        when(emailVerificationRepository.findByEmailAndPurpose(EMAIL, PURPOSE)).thenReturn(Optional.empty());
        when(emailVerificationRepository.save(any())).thenThrow(new DataIntegrityViolationException("unique"));

        assertThatThrownBy(() -> service.sendCode(EMAIL, PURPOSE)).isInstanceOf(TooManyRequestsException.class);

        verifyNoInteractions(emailService);
    }

    // 예외를 삼키지 않고 올려야 GlobalExceptionHandler가 502로 응답할 수 있음
    @Test
    void 메일_발송이_실패하면_예외가_그대로_올라간다() {
        when(emailVerificationRepository.findByEmailAndPurpose(EMAIL, PURPOSE)).thenReturn(Optional.empty());
        doThrow(new MailSendException("smtp down")).when(emailService).send(eq(EMAIL), anyString(), anyString());

        assertThatThrownBy(() -> service.sendCode(EMAIL, PURPOSE)).isInstanceOf(MailException.class);
    }

    // ===== 인증번호 확인 =====

    @Test
    void 인증번호를_요청한_적이_없으면_거부한다() {
        when(emailVerificationRepository.findByEmailAndPurpose(EMAIL, PURPOSE)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.verifyCode(EMAIL, CODE, PURPOSE))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("먼저 요청");
    }

    @Test
    void 번호가_맞으면_인증_완료로_기록하고_가입_토큰을_발급한다() {
        EmailVerification existing = verificationSentAt(LocalDateTime.now());
        when(emailVerificationRepository.findByEmailAndPurpose(EMAIL, PURPOSE)).thenReturn(Optional.of(existing));

        String token = service.verifyCode(EMAIL, CODE, PURPOSE);

        assertThat(token).matches("[0-9a-f]{64}");
        assertThat(existing.matchesProofToken(token)).isTrue();
        assertThat(existing.isVerifiedWithin(LocalDateTime.now(), EmailVerificationService.VERIFIED_VALID_FOR)).isTrue();
        verify(emailVerificationRepository).save(existing);
    }

    // 예외 전에 저장하지 않으면 틀린 횟수가 DB에 남지 않아 5번 제한이 무력해짐
    @Test
    void 번호가_틀리면_틀린_횟수를_저장하고_거부한다() {
        EmailVerification existing = verificationSentAt(LocalDateTime.now());
        when(emailVerificationRepository.findByEmailAndPurpose(EMAIL, PURPOSE)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.verifyCode(EMAIL, "000000", PURPOSE))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("올바르지");

        verify(emailVerificationRepository).save(existing);
        assertThat(existing.isVerifiedWithin(LocalDateTime.now(), EmailVerificationService.VERIFIED_VALID_FOR)).isFalse();
    }

    @Test
    void 틀리면_남은_시도_횟수를_안내한다() {
        EmailVerification existing = verificationSentAt(LocalDateTime.now());
        when(emailVerificationRepository.findByEmailAndPurpose(EMAIL, PURPOSE)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.verifyCode(EMAIL, "000000", PURPOSE))
                .hasMessageContaining("남은 시도 4번");
        assertThatThrownBy(() -> service.verifyCode(EMAIL, "000000", PURPOSE))
                .hasMessageContaining("남은 시도 3번");
    }

    @Test
    void 마지막_기회까지_틀리면_잠겼다고_안내한다() {
        EmailVerification existing = verificationSentAt(LocalDateTime.now());
        when(emailVerificationRepository.findByEmailAndPurpose(EMAIL, PURPOSE)).thenReturn(Optional.of(existing));

        for (int i = 0; i < EmailVerificationService.MAX_ATTEMPTS - 1; i++) {
            assertThatThrownBy(() -> service.verifyCode(EMAIL, "000000", PURPOSE)).isInstanceOf(BadRequestException.class);
        }

        assertThatThrownBy(() -> service.verifyCode(EMAIL, "000000", PURPOSE))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("10분 동안 인증할 수 없습니다");
    }

    @Test
    void 다섯_번_틀리면_잠겨서_맞는_번호도_거부한다() {
        EmailVerification existing = verificationSentAt(LocalDateTime.now());
        when(emailVerificationRepository.findByEmailAndPurpose(EMAIL, PURPOSE)).thenReturn(Optional.of(existing));

        for (int i = 0; i < EmailVerificationService.MAX_ATTEMPTS; i++) {
            assertThatThrownBy(() -> service.verifyCode(EMAIL, "000000", PURPOSE)).isInstanceOf(BadRequestException.class);
        }

        assertThatThrownBy(() -> service.verifyCode(EMAIL, CODE, PURPOSE))
                .isInstanceOf(TooManyRequestsException.class)
                .hasMessageContaining("10분 뒤에 다시 시도");
        assertThat(existing.isVerifiedWithin(LocalDateTime.now(), EmailVerificationService.VERIFIED_VALID_FOR)).isFalse();
        verify(emailVerificationRepository, times(EmailVerificationService.MAX_ATTEMPTS)).save(existing); // 잠긴 뒤에는 더 저장하지 않음
    }

    // 잠금 중에 새 번호를 받을 수 있으면 틀린 횟수가 초기화되어 잠금이 의미가 없어짐
    @Test
    void 잠겨_있는_동안에는_인증번호를_다시_받을_수_없다() {
        EmailVerification existing = verificationSentAt(LocalDateTime.now().minusMinutes(1));
        when(emailVerificationRepository.findByEmailAndPurpose(EMAIL, PURPOSE)).thenReturn(Optional.of(existing));
        for (int i = 0; i < EmailVerificationService.MAX_ATTEMPTS; i++) {
            assertThatThrownBy(() -> service.verifyCode(EMAIL, "000000", PURPOSE)).isInstanceOf(BadRequestException.class);
        }

        assertThatThrownBy(() -> service.sendCode(EMAIL, PURPOSE))
                .isInstanceOf(TooManyRequestsException.class)
                .hasMessageContaining("다시 시도");

        verifyNoInteractions(emailService);
    }

    @Test
    void 잠금이_풀린_뒤에는_새_번호를_받고_다시_시도할_수_있다() {
        // 11분 전에 보낸 번호를 5번 틀려 잠갔고, 그 잠금(10분)이 이미 풀린 상태
        LocalDateTime longAgo = LocalDateTime.now().minusMinutes(11);
        EmailVerification existing = verificationSentAt(longAgo);
        for (int i = 0; i < EmailVerificationService.MAX_ATTEMPTS; i++) {
            existing.recordFailedAttempt(longAgo, EmailVerificationService.MAX_ATTEMPTS, EmailVerificationService.LOCK_DURATION);
        }
        when(emailVerificationRepository.findByEmailAndPurpose(EMAIL, PURPOSE)).thenReturn(Optional.of(existing));

        service.sendCode(EMAIL, PURPOSE);

        ArgumentCaptor<String> mailText = ArgumentCaptor.forClass(String.class);
        verify(emailService).send(eq(EMAIL), anyString(), mailText.capture());
        service.verifyCode(EMAIL, extractCode(mailText.getValue()), PURPOSE);
        assertThat(existing.isVerifiedWithin(LocalDateTime.now(), EmailVerificationService.VERIFIED_VALID_FOR)).isTrue();
    }

    // 잠금이 풀린 뒤에 예전 번호로 대입을 이어 가지 못해야 함
    @Test
    void 잠금이_풀려도_예전_번호는_쓸_수_없다() {
        LocalDateTime longAgo = LocalDateTime.now().minusMinutes(11);
        EmailVerification existing = verificationSentAt(longAgo);
        for (int i = 0; i < EmailVerificationService.MAX_ATTEMPTS; i++) {
            existing.recordFailedAttempt(longAgo, EmailVerificationService.MAX_ATTEMPTS, EmailVerificationService.LOCK_DURATION);
        }
        when(emailVerificationRepository.findByEmailAndPurpose(EMAIL, PURPOSE)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.verifyCode(EMAIL, CODE, PURPOSE))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("만료");
    }

    @Test
    void 만료된_번호는_맞아도_거부한다() {
        LocalDateTime longAgo = LocalDateTime.now().minus(EmailVerificationService.CODE_VALID_FOR).minusSeconds(1);
        EmailVerification existing = verificationSentAt(longAgo);
        when(emailVerificationRepository.findByEmailAndPurpose(EMAIL, PURPOSE)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.verifyCode(EMAIL, CODE, PURPOSE))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("만료");

        assertThat(existing.isVerifiedWithin(LocalDateTime.now(), EmailVerificationService.VERIFIED_VALID_FOR)).isFalse();
        verify(emailVerificationRepository, never()).save(any());
    }

    @Test
    void 번호_확인에서도_이메일을_정규화해서_조회한다() {
        when(emailVerificationRepository.findByEmailAndPurpose(EMAIL, PURPOSE))
                .thenReturn(Optional.of(verificationSentAt(LocalDateTime.now())));

        service.verifyCode("  A@Example.COM ", CODE, PURPOSE);

        verify(emailVerificationRepository).findByEmailAndPurpose(EMAIL, PURPOSE);
    }

    // ===== 가입 전 인증 확인 =====

    @Test
    void 인증_기록이_없으면_가입을_거부한다() {
        when(emailVerificationRepository.findByEmailAndPurpose(EMAIL, PURPOSE)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.checkVerified(EMAIL, PURPOSE))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("인증이 필요");
    }

    @Test
    void 번호만_받고_확인하지_않았으면_가입을_거부한다() {
        when(emailVerificationRepository.findByEmailAndPurpose(EMAIL, PURPOSE))
                .thenReturn(Optional.of(verificationSentAt(LocalDateTime.now())));

        assertThatThrownBy(() -> service.checkVerified(EMAIL, PURPOSE)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void 인증한_직후에는_가입을_허용한다() {
        EmailVerification existing = verificationSentAt(LocalDateTime.now());
        existing.markVerified(LocalDateTime.now());
        when(emailVerificationRepository.findByEmailAndPurpose(EMAIL, PURPOSE)).thenReturn(Optional.of(existing));

        assertThatCode(() -> service.checkVerified(EMAIL, PURPOSE)).doesNotThrowAnyException();
    }

    @Test
    void 인증_유효_시간이_지나면_가입을_거부한다() {
        EmailVerification existing = verificationSentAt(LocalDateTime.now());
        existing.markVerified(LocalDateTime.now().minus(EmailVerificationService.VERIFIED_VALID_FOR).minusSeconds(1));
        when(emailVerificationRepository.findByEmailAndPurpose(EMAIL, PURPOSE)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.checkVerified(EMAIL, PURPOSE)).isInstanceOf(BadRequestException.class);
    }

    // ===== 가입 후 인증 기록 삭제 =====

    @Test
    void 인증_기록이_있으면_삭제한다() {
        EmailVerification existing = verificationSentAt(LocalDateTime.now());
        when(emailVerificationRepository.findByEmailAndPurpose(EMAIL, PURPOSE)).thenReturn(Optional.of(existing));

        service.remove("  A@Example.COM ", PURPOSE);

        verify(emailVerificationRepository).delete(existing);
    }

    @Test
    void 인증_기록이_없어도_삭제는_오류_없이_끝난다() {
        when(emailVerificationRepository.findByEmailAndPurpose(EMAIL, PURPOSE)).thenReturn(Optional.empty());

        assertThatCode(() -> service.remove(EMAIL, PURPOSE)).doesNotThrowAnyException();

        verify(emailVerificationRepository, never()).delete(any());
    }

    // ===== 재설정용 번호 확인과 토큰 (verifyCodeAndIssueToken, consumeVerified) =====

    @Test
    void 번호가_맞으면_인증_완료로_기록하고_64자리_토큰을_발급한다() {
        EmailVerification existing = verificationSentAt(LocalDateTime.now().minusMinutes(1));
        when(emailVerificationRepository.findByEmailAndPurpose(EMAIL, PURPOSE)).thenReturn(Optional.of(existing));

        String token = service.verifyCodeAndIssueToken(EMAIL, CODE, PURPOSE);

        assertThat(token).matches("^[0-9a-f]{64}$");
        assertThat(existing.matchesProofToken(token)).isTrue();
        assertThat(existing.isVerifiedWithin(LocalDateTime.now(), EmailVerificationService.VERIFIED_VALID_FOR)).isTrue();
        verify(emailVerificationRepository).save(existing);
        verify(emailVerificationRepository, never()).delete(any());
    }

    // 사유별로 문구가 다르면 이 이메일이 가입자인지 알아낼 수 있음
    @Test
    void 기록이_없거나_만료됐거나_틀려도_모두_같은_문구로_응답한다() {
        when(emailVerificationRepository.findByEmailAndPurpose(EMAIL, PURPOSE)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.verifyCodeAndIssueToken(EMAIL, CODE, PURPOSE))
                .isInstanceOf(BadRequestException.class).hasMessage(EmailVerificationService.INVALID_CODE_MESSAGE);

        EmailVerification expired = verificationSentAt(LocalDateTime.now().minusMinutes(6));
        when(emailVerificationRepository.findByEmailAndPurpose(EMAIL, PURPOSE)).thenReturn(Optional.of(expired));
        assertThatThrownBy(() -> service.verifyCodeAndIssueToken(EMAIL, CODE, PURPOSE))
                .isInstanceOf(BadRequestException.class).hasMessage(EmailVerificationService.INVALID_CODE_MESSAGE);

        EmailVerification valid = verificationSentAt(LocalDateTime.now().minusMinutes(1));
        when(emailVerificationRepository.findByEmailAndPurpose(EMAIL, PURPOSE)).thenReturn(Optional.of(valid));
        assertThatThrownBy(() -> service.verifyCodeAndIssueToken(EMAIL, "000000", PURPOSE))
                .isInstanceOf(BadRequestException.class).hasMessage(EmailVerificationService.INVALID_CODE_MESSAGE);
        assertThat(valid.matchesProofToken("anything")).isFalse();
    }

    @Test
    void 번호가_틀리면_틀린_횟수를_저장하고_5번_틀리면_잠근다() {
        EmailVerification existing = verificationSentAt(LocalDateTime.now().minusMinutes(1));
        when(emailVerificationRepository.findByEmailAndPurpose(EMAIL, PURPOSE)).thenReturn(Optional.of(existing));

        for (int i = 0; i < EmailVerificationService.MAX_ATTEMPTS; i++) {
            assertThatThrownBy(() -> service.verifyCodeAndIssueToken(EMAIL, "000000", PURPOSE)).isInstanceOf(BadRequestException.class);
        }

        verify(emailVerificationRepository, times(EmailVerificationService.MAX_ATTEMPTS)).save(existing);
        assertThat(existing.isLocked(LocalDateTime.now())).isTrue();
        // 잠긴 뒤에는 맞는 번호여도 거부
        assertThatThrownBy(() -> service.verifyCodeAndIssueToken(EMAIL, CODE, PURPOSE)).isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void 토큰이_맞으면_인증_기록을_지워서_한_번_쓴_인증은_다시_쓸_수_없다() {
        EmailVerification existing = verificationSentAt(LocalDateTime.now().minusMinutes(1));
        when(emailVerificationRepository.findByEmailAndPurpose(EMAIL, PURPOSE)).thenReturn(Optional.of(existing));
        String token = service.verifyCodeAndIssueToken(EMAIL, CODE, PURPOSE);

        service.consumeVerified(EMAIL, token, PURPOSE);

        verify(emailVerificationRepository).delete(existing);
    }

    // 이메일만 알고 번호를 맞히지 못한 사람이 재설정하지 못해야 함 (계정 가로채기 방지)
    @Test
    void 토큰이_틀리거나_인증_전이거나_시간이_지났으면_거부한다() {
        EmailVerification verified = verificationSentAt(LocalDateTime.now().minusMinutes(1));
        verified.markVerified(LocalDateTime.now());
        verified.issueProofToken("a".repeat(64));
        when(emailVerificationRepository.findByEmailAndPurpose(EMAIL, PURPOSE)).thenReturn(Optional.of(verified));
        assertThatThrownBy(() -> service.consumeVerified(EMAIL, "b".repeat(64), PURPOSE))
                .isInstanceOf(BadRequestException.class).hasMessage(EmailVerificationService.INVALID_PROOF_MESSAGE);

        EmailVerification notVerified = verificationSentAt(LocalDateTime.now().minusMinutes(1));
        when(emailVerificationRepository.findByEmailAndPurpose(EMAIL, PURPOSE)).thenReturn(Optional.of(notVerified));
        assertThatThrownBy(() -> service.consumeVerified(EMAIL, "a".repeat(64), PURPOSE))
                .isInstanceOf(BadRequestException.class);

        EmailVerification old = verificationSentAt(LocalDateTime.now().minusMinutes(30));
        old.markVerified(LocalDateTime.now().minusMinutes(11));
        old.issueProofToken("a".repeat(64));
        when(emailVerificationRepository.findByEmailAndPurpose(EMAIL, PURPOSE)).thenReturn(Optional.of(old));
        assertThatThrownBy(() -> service.consumeVerified(EMAIL, "a".repeat(64), PURPOSE))
                .isInstanceOf(BadRequestException.class);

        when(emailVerificationRepository.findByEmailAndPurpose(EMAIL, PURPOSE)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.consumeVerified(EMAIL, "a".repeat(64), PURPOSE))
                .isInstanceOf(BadRequestException.class);

        verify(emailVerificationRepository, never()).delete(any());
    }

    @Test
    void 번호를_다시_받으면_이전_토큰은_쓸_수_없다() {
        EmailVerification existing = verificationSentAt(LocalDateTime.now().minusMinutes(1));
        existing.markVerified(LocalDateTime.now());
        existing.issueProofToken("a".repeat(64));

        existing.reissue("654321", LocalDateTime.now(), EmailVerificationService.CODE_VALID_FOR);

        assertThat(existing.matchesProofToken("a".repeat(64))).isFalse();
    }

    @Test
    void 재설정_메일은_가입_메일과_다른_제목을_쓴다() {
        when(emailVerificationRepository.findByEmailAndPurpose(EMAIL, VerificationPurpose.PASSWORD_RESET)).thenReturn(Optional.empty());

        service.sendCode(EMAIL, VerificationPurpose.PASSWORD_RESET);

        ArgumentCaptor<String> subject = ArgumentCaptor.forClass(String.class);
        verify(emailService).send(eq(EMAIL), subject.capture(), anyString());
        assertThat(subject.getValue()).contains("비밀번호 재설정");
    }
}
