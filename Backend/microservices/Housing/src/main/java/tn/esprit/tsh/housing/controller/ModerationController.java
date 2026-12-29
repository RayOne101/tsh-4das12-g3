
package tn.esprit.tsh.housing.controller;

import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.*;

import tn.esprit.tsh.housing.dto.ListingResponse;
import tn.esprit.tsh.housing.dto.ModerationRequest;
import tn.esprit.tsh.housing.service.HousingService;

import java.util.UUID;

@RestController
@RequestMapping("/api/logements/moderation")
@SecurityRequirement(name = "bearerAuth")
public class ModerationController {

 private final HousingService service;

 public ModerationController(HousingService service) {
  this.service = service;
 }

 // Consulter les annonces en attente
 @SecurityRequirement(name = "bearerAuth")
 @GetMapping("/en-attente")
 public Page<ListingResponse> queue(
         @ParameterObject
         @PageableDefault(
                 size = 20,
                 sort = "createdAt",
                 direction = Sort.Direction.ASC
         )
         Pageable pageable
 ) {
  return service.moderationQueue(pageable);
 }

 // Approuver une annonce
 @SecurityRequirement(name = "bearerAuth")
 @PostMapping("/{id}/approve")
 public ListingResponse approve(
         @PathVariable UUID id
 ) {
  return service.approve(id);
 }

 // Rejeter une annonce
 @SecurityRequirement(name = "bearerAuth")
 @PostMapping("/{id}/reject")
 public ListingResponse reject(
         @PathVariable UUID id,
         @Valid @RequestBody ModerationRequest request
 ) {
  return service.reject(id, request.note());
 }

 // Retirer une annonce
 @SecurityRequirement(name = "bearerAuth")
 @PostMapping("/{id}/remove")
 public ListingResponse remove(
         @PathVariable UUID id,
         @Valid @RequestBody(required = false) ModerationRequest request
 ) {
  return service.moderateRemove(
          id,
          request == null ? null : request.note()
  );
 }
}
