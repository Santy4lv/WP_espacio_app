package com.espacio.backend.scheduling.application.port.in;

import com.espacio.backend.scheduling.domain.VisitRequest;
import java.util.UUID;

public interface CheckInVisitUseCase {

    VisitRequest confirmVisitAndIssueQr(UUID visitId, String actorId);

    VisitRequest checkInWithQr(UUID visitId, String rawToken, String actorId);
}
