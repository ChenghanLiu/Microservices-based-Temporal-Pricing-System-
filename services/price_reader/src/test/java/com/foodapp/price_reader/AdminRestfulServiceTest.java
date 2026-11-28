package com.foodapp.price_reader;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.foodapp.price_reader.adapters.api.dto.PriceIntervalUpdateRequest;
import com.foodapp.price_reader.domain.models.*;
import com.foodapp.price_reader.domain.service.*;
import com.foodapp.price_reader.mapper.PriceIntervalMapper;
import com.foodapp.price_reader.persistence.repository.jpa.JpaPriceSnapshotIntervalRepository;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AdminRestfulServiceTest {
    @Test void patchPreservesUnspecifiedFieldsAndValidatesMergedPrice() throws Exception {
        var repo = mock(JpaPriceSnapshotIntervalRepository.class);
        var mapper = new PriceIntervalMapper(new ObjectMapper());
        var old = new PriceInterval("id", new PriceKey("tenant", "store", "sku", null, null),
                Instant.parse("2026-01-01T00:00:00Z"), null, 90, "CAD",
                new ObjectMapper().readTree("{\"regularPrice\":100,\"taxRate\":0}"), null, null);
        when(repo.findById("id")).thenReturn(Optional.of(mapper.toEntity(old)));
        var service = new AdminRestfulService(repo, mapper, mock(PriceQueryService.class), mock(TimelineService.class));
        service.updateInterval("id", new PriceIntervalUpdateRequest(null, "USD", null, null, null));
        verify(repo).save(argThat(entity -> entity.getEffectivePriceCents() == 90 && entity.getCurrency().equals("USD")));
        clearInvocations(repo);
        assertThrows(IllegalArgumentException.class,
                () -> service.updateInterval("id", new PriceIntervalUpdateRequest(101, null, null, null, null)));
        verify(repo, never()).save(any());
    }
}
