package tn.esprit.tsh.housing.service;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.tsh.housing.exception.StorageException;
import java.io.InputStream;
import java.util.Map;
import java.util.UUID;
@Service
public class MediaStorageService {
 private static final Map<String,String> TYPES=Map.of("image/jpeg","jpg","image/png","png","image/webp","webp");
 private final MinioClient client; private final String bucket; private final long maxBytes;
 public MediaStorageService(MinioClient client,@Value("${minio.bucket}") String bucket,@Value("${minio.max-file-size}") long maxBytes){this.client=client;this.bucket=bucket;this.maxBytes=maxBytes;}
 public String upload(UUID listingId,MultipartFile file){if(file==null||file.isEmpty())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Un fichier image est obligatoire");if(file.getSize()>maxBytes)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Image trop volumineuse (maximum 5 Mo)");String extension=TYPES.get(file.getContentType());if(extension==null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Format image accepté : JPEG, PNG ou WebP");String key="listings/"+listingId+"/"+UUID.randomUUID()+"."+extension;try(InputStream in=file.getInputStream()){client.putObject(PutObjectArgs.builder().bucket(bucket).object(key).stream(in,file.getSize(),-1).contentType(file.getContentType()).build());return key;}catch(Exception e){throw new StorageException("Le stockage des photos est indisponible",e);}}
 public void delete(String key){try{client.removeObject(RemoveObjectArgs.builder().bucket(bucket).object(key).build());}catch(Exception e){throw new StorageException("Impossible de supprimer la photo du stockage",e);}}
}
