package com.swaploop;

import com.swaploop.agent.MatchingAgent;
import com.swaploop.match.ExchangeService;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.*;

class ScanTest {
    @Test
    void oneFailedExpiryDoesNotBlockOtherPlansOrRescan() {
        var service = mock(ExchangeService.class);
        when(service.due()).thenReturn(List.of(7L, 9L));
        doThrow(new IllegalStateException()).when(service).expire(7L);
        when(service.snapshot()).thenReturn(new ExchangeService.Pool(Map.of(), List.of(), Set.of()));
        new MatchingAgent(service).scan();
        verify(service).expire(9L);
        verify(service).snapshot();
    }
}
