package tn.esprit.tsh.housing.repository;
import org.springframework.data.jpa.domain.Specification;
import tn.esprit.tsh.housing.entity.*;
import java.math.BigDecimal;
import java.time.LocalDate;
public final class ListingSpecifications {
 private ListingSpecifications() {}
 public static Specification<HousingListing> publicSearch(String city,String district,ListingType type,BigDecimal minRent,BigDecimal maxRent,Boolean furnished,Integer minBedrooms,LocalDate availableBy){
  Specification<HousingListing> s=(root,q,cb)->cb.equal(root.get("status"),ListingStatus.APPROVED);
  if(city!=null&&!city.isBlank())s=s.and((r,q,cb)->cb.like(cb.lower(r.get("city")),"%"+city.trim().toLowerCase()+"%"));
  if(district!=null&&!district.isBlank())s=s.and((r,q,cb)->cb.like(cb.lower(r.get("district")),"%"+district.trim().toLowerCase()+"%"));
  if(type!=null)s=s.and((r,q,cb)->cb.equal(r.get("type"),type));
  if(minRent!=null)s=s.and((r,q,cb)->cb.greaterThanOrEqualTo(r.get("rent"),minRent));
  if(maxRent!=null)s=s.and((r,q,cb)->cb.lessThanOrEqualTo(r.get("rent"),maxRent));
  if(furnished!=null)s=s.and((r,q,cb)->cb.equal(r.get("furnished"),furnished));
  if(minBedrooms!=null)s=s.and((r,q,cb)->cb.greaterThanOrEqualTo(r.get("bedroomCount"),minBedrooms));
  if(availableBy!=null)s=s.and((r,q,cb)->cb.lessThanOrEqualTo(r.get("availableFrom"),availableBy));
  return s;
 }
}
