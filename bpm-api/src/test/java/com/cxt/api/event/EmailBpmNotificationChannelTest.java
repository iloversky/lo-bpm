package com.cxt.api.event;

import com.cxt.api.identity.BpmIdentityModels;
import com.cxt.api.identity.BpmIdentityProvider;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class EmailBpmNotificationChannelTest {

    @Test
    public void sendsToExplicitAddressWithConfiguredFrom() {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        EmailBpmNotificationChannel channel = new EmailBpmNotificationChannel();
        channel.setMailSender(mailSender);
        channel.setLegacyFrom("noreply@example.com");
        BpmRenderedNotification n = new BpmRenderedNotification();
        n.systemCode = "S1";
        n.title = "待办提醒";
        n.content = "请处理";
        n.target = "user@example.com";
        n.actionUrl = "https://bpm.example/task/1";

        channel.send(n);

        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(captor.capture());
        assertEquals("noreply@example.com", captor.getValue().getFrom());
        assertEquals("user@example.com", captor.getValue().getTo()[0]);
        assertTrue(captor.getValue().getText().contains("https://bpm.example/task/1"));
    }

    @Test
    public void resolvesUsernameToEmailThroughIdentityProvider() {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        BpmIdentityProvider identityProvider = mock(BpmIdentityProvider.class);
        BpmIdentityModels.User user = new BpmIdentityModels.User();
        user.email = "zhangsan@example.com";
        when(identityProvider.getUser("S1", "ZHANGSAN")).thenReturn(user);
        EmailBpmNotificationChannel channel = new EmailBpmNotificationChannel();
        channel.setMailSender(mailSender);
        channel.setIdentityProvider(identityProvider);
        BpmRenderedNotification n = new BpmRenderedNotification();
        n.systemCode = "S1";
        n.title = "待办提醒";
        n.content = "请处理";
        n.target = "ZHANGSAN";

        channel.send(n);

        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(captor.capture());
        assertEquals("zhangsan@example.com", captor.getValue().getTo()[0]);
    }

    @Test
    public void failsWithClearMessageWhenUsernameEmailCannotBeResolved() {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        EmailBpmNotificationChannel channel = new EmailBpmNotificationChannel();
        channel.setMailSender(mailSender);
        BpmRenderedNotification n = new BpmRenderedNotification();
        n.systemCode = "S1";
        n.title = "待办提醒";
        n.content = "请处理";
        n.target = "ZHANGSAN";
        try {
            channel.send(n);
            fail("unresolved username should fail");
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("无法解析收件人邮箱"));
        }
        verify(mailSender, org.mockito.Mockito.never()).send(any(SimpleMailMessage.class));
    }
}