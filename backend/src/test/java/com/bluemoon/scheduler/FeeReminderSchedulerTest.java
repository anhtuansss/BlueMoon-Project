package com.bluemoon.scheduler;

import com.bluemoon.dto.notification.FeeReminderRunResponse;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class FeeReminderSchedulerTest {

    @Test
    void dailyRunSendsRemindersAsSystemWithAllObligationsVisible() {
        NotificationService service = mock(NotificationService.class);
        when(service.sendFeeReminders(any())).thenReturn(new FeeReminderRunResponse(true, 3, 2, "ok"));

        new FeeReminderScheduler(service).sendDailyFeeReminders();

        ArgumentCaptor<UserPrincipal> operator = ArgumentCaptor.forClass(UserPrincipal.class);
        verify(service).sendFeeReminders(operator.capture());
        assertEquals("BQT", operator.getValue().getRole());
    }

    @Test
    void failureOfOneRunDoesNotPropagateSoLaterDaysStillRun() {
        NotificationService service = mock(NotificationService.class);
        when(service.sendFeeReminders(any())).thenThrow(new IllegalStateException("db down"));

        assertDoesNotThrow(() -> new FeeReminderScheduler(service).sendDailyFeeReminders());
    }
}
