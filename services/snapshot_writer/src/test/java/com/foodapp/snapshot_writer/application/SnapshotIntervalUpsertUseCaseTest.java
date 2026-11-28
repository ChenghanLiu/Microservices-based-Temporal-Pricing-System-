package com.foodapp.snapshot_writer.application;

import com.foodapp.snapshot_writer.infrastructure.persistence.SnapshotIntervalWriteRepository;
import com.foodapp.snapshot_writer.message.dto.PriceSnapshotIntervalUpsertedEvent;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class SnapshotIntervalUpsertUseCaseTest {
    SnapshotIntervalWriteRepository repository=mock(SnapshotIntervalWriteRepository.class);
    SnapshotIntervalUpsertUseCase service=new SnapshotIntervalUpsertUseCase(repository);
    PriceSnapshotIntervalUpsertedEvent event(int price) { return new PriceSnapshotIntervalUpsertedEvent(UUID.randomUUID().toString(),"1","10","100","0","1",Instant.EPOCH,null,price,"CAD",Map.of("regularPrice",price,"taxRate",0),"request:1",1); }
    @Test void ignoresDuplicateOrStaleAggregateVersions() {
        var event=event(999);when(repository.claimVersion("request:1",1)).thenReturn(false);
        assertFalse(service.handle(event));verify(repository,never()).upsert(any());
    }
    @Test void validatesBeforeWriting() { assertThrows(IllegalArgumentException.class,()->service.handle(event(-1)));verifyNoInteractions(repository); }
    @Test void locksKeyBeforeClaimingAndWriting() {
        var event=event(999);when(repository.claimVersion("request:1",1)).thenReturn(true);
        assertTrue(service.handle(event));
        var order=inOrder(repository);order.verify(repository).lockPriceKey(event.priceKey());order.verify(repository).claimVersion("request:1",1);order.verify(repository).upsert(event);
    }
}
