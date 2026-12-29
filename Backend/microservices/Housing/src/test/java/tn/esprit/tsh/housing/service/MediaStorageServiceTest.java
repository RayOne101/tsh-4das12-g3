package tn.esprit.tsh.housing.service;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import tn.esprit.tsh.housing.exception.StorageException;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
class MediaStorageServiceTest {
 @Test void minioFailureBecomesStorageException() throws Exception {MinioClient client=mock(MinioClient.class);doThrow(new RuntimeException("offline")).when(client).putObject(any(PutObjectArgs.class));var service=new MediaStorageService(client,"tsh-housing",5_242_880);var file=new MockMultipartFile("file","house.png","image/png",new byte[]{1,2,3});assertThrows(StorageException.class,()->service.upload(UUID.randomUUID(),file));}
 @Test void rejectsUnsupportedMimeBeforeMinioCall(){MinioClient client=mock(MinioClient.class);var service=new MediaStorageService(client,"tsh-housing",5_242_880);var file=new MockMultipartFile("file","a.txt","text/plain",new byte[]{1});assertThrows(org.springframework.web.server.ResponseStatusException.class,()->service.upload(UUID.randomUUID(),file));verifyNoInteractions(client);}
 @Test void rejectsTooLargeImage(){MinioClient client=mock(MinioClient.class);var service=new MediaStorageService(client,"tsh-housing",2);var file=new MockMultipartFile("file","a.png","image/png",new byte[]{1,2,3});assertThrows(org.springframework.web.server.ResponseStatusException.class,()->service.upload(UUID.randomUUID(),file));verifyNoInteractions(client);}
}
