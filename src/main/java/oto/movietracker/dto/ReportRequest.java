package oto.movietracker.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import oto.movietracker.entities.enums.ReportReason;

public record ReportRequest(
        @NotNull ReportReason reason,
        @Size(max = 300) String details
) {
}
