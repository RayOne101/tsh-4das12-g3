package tn.esprit.tsh.housing.dto;
import java.time.LocalDateTime;
import java.util.UUID;
public record PhotoResponse(UUID id,String url,String contentType,long fileSize,LocalDateTime createdAt) {}
