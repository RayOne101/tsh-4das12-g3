package tn.esprit.tsh.housing.dto;
import jakarta.validation.constraints.Size;
public record ModerationRequest(@Size(max=1000) String note) {}
