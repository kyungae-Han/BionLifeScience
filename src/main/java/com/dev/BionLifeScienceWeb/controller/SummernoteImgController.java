package com.dev.BionLifeScienceWeb.controller;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
public class SummernoteImgController{

		@Value("${spring.upload.path}")
		private String commonPath;

	/**
	 * 저장할 파일 이름을 만든다. 올린 이름은 확장자만 쓰고 버린다.
	 *
	 * 올린 이름을 그대로 쓰면 한글이 든 이름에서 운영 서버가 500 을 낸다.
	 * 리눅스 JVM 의 파일명 인코딩이 ASCII 라 java.nio 가 경로로 바꾸지 못하고
	 * InvalidPathException 을 던진다 (2026-11-30 운영 로그 확인).
	 * 윈도우 로컬에서는 통과해서 로컬 테스트로는 잡히지 않는다.
	 *
	 * 배너·회사소개·페이지 비주얼 업로드와 같은 방식이다.
	 */
	private String savedName(String original) throws IOException {
		String lower = original == null ? "" : original.toLowerCase();

		if (!(lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png")
				|| lower.endsWith(".gif") || lower.endsWith(".webp"))) {
			throw new IOException("허용되지 않는 이미지 확장자입니다.");
		}

		String ext = lower.substring(lower.lastIndexOf('.'));
		return UUID.randomUUID().toString().replace("-", "") + ext;
	}
	
	 	@GetMapping("/upload/notice/editor/{dateDir}/{fileName:.+}")
		public ResponseEntity<Resource> getNoticeImage(
				@PathVariable String dateDir,
				@PathVariable String fileName) throws IOException {
		    Path baseDir = Paths.get(System.getProperty("user.dir"), "upload", "front", "images", "notice","editor")
		            .toAbsolutePath().normalize();

		    Path filePath = baseDir.resolve(dateDir).resolve(fileName).normalize();

		    // 경로 조작 방지 + 존재 확인
		    if (!filePath.startsWith(baseDir) || !Files.exists(filePath)) {
		        return ResponseEntity.notFound().build();
		    }

		    Resource resource = new UrlResource(filePath.toUri());
		    if (!resource.exists() || !resource.isReadable()) {
		        return ResponseEntity.notFound().build();
		    }

		    String contentType = Files.probeContentType(filePath);
		    MediaType mediaType = (contentType != null)
		            ? MediaType.parseMediaType(contentType)
		            : MediaType.APPLICATION_OCTET_STREAM;

		    return ResponseEntity.ok()
		            .header(HttpHeaders.CACHE_CONTROL, "no-cache")
		            .contentType(mediaType)
		            .body(resource);
		}
	 	
	 	
	 	@PostMapping("/admin/notice/image")
		public Map<String, String> uploadBrandImagge(@RequestParam("file") MultipartFile file) throws IOException {
			
			String today = new SimpleDateFormat("yyyy-MM-dd").format(new Date());
			
			String original = file.getOriginalFilename() == null ? "file" : file.getOriginalFilename();
			
			String fileName = savedName(original);

		    // 저장 경로 (서버 내부)
		    Path saveDir  = Paths.get(System.getProperty("user.dir"), "upload", "front", "images", "notice","editor" ,today);
		    Files.createDirectories(saveDir);

		    Path savePath = saveDir.resolve(fileName).normalize();
		    
		    if(!savePath.startsWith(saveDir.normalize())) {
		    	throw new IOException("Invalid file path");
		    }
		    
		    file.transferTo(savePath.toFile());

		    // 상품등록처럼 상대경로만 주기
		    String url = "/upload/notice/editor/"+ today + "/" + fileName;

		    return Map.of("url", url);
		}
	 	
	 	
	 	@GetMapping("/upload/page/editor/{dateDir}/{fileName:.+}")
	    public ResponseEntity<Resource> getPageImage(
	            @PathVariable String dateDir,
	            @PathVariable String fileName) throws IOException {

	        Path baseDir = Paths.get(System.getProperty("user.dir"),
	                "upload", "front", "images", "page", "editor")
	                .toAbsolutePath().normalize();

	        Path filePath = baseDir.resolve(dateDir).resolve(fileName).normalize();

	        if (!filePath.startsWith(baseDir) || !Files.exists(filePath)) {
	            return ResponseEntity.notFound().build();
	        }

	        Resource resource = new UrlResource(filePath.toUri());
	        if (!resource.exists() || !resource.isReadable()) {
	            return ResponseEntity.notFound().build();
	        }

	        String contentType = Files.probeContentType(filePath);
	        MediaType mediaType = (contentType != null)
	                ? MediaType.parseMediaType(contentType)
	                : MediaType.APPLICATION_OCTET_STREAM;

	        return ResponseEntity.ok()
	                .header(HttpHeaders.CACHE_CONTROL, "no-cache")
	                .contentType(mediaType)
	                .body(resource);
	    }

	    @PostMapping("/admin/pageManager/image")
	    public Map<String, String> uploadPageImage(@RequestParam("file") MultipartFile file) throws IOException {

	        String original = file.getOriginalFilename() == null ? "file" : file.getOriginalFilename();

	        String today = new SimpleDateFormat("yyyy-MM-dd").format(new Date());
	        String fileName = savedName(original);

	        Path saveDir = Paths.get(System.getProperty("user.dir"),
	                "upload", "front", "images", "page", "editor", today);
	        Files.createDirectories(saveDir);

	        Path savePath = saveDir.resolve(fileName).normalize();

	        if (!savePath.startsWith(saveDir.normalize())) {
	            throw new IOException("Invalid file path");
	        }

	        file.transferTo(savePath.toFile());

	        String url = "/upload/page/editor/" + today + "/" + fileName;

	        return Map.of("url", url);
	    }
		
		

	 	@PostMapping("/admin/brandProduct/image")
		public Map<String, String> uploadBrandProductImage(@RequestParam("file") MultipartFile file) throws IOException {

		    String original = file.getOriginalFilename() == null ? "file" : file.getOriginalFilename();

		    String today = new SimpleDateFormat("yyyy-MM-dd").format(new Date());
		    String fileName = savedName(original);

		    // 제품 이미지와 같은 업로드 폴더 아래에 둔다. /upload/** 로 그대로 나간다.
		    Path saveDir = Paths.get(commonPath, "brandproduct", "editor", today)
		            .toAbsolutePath().normalize();
		    Files.createDirectories(saveDir);

		    Path savePath = saveDir.resolve(fileName).normalize();

		    if (!savePath.startsWith(saveDir)) {
		        throw new IOException("Invalid file path");
		    }

		    file.transferTo(savePath.toFile());

		    return Map.of("url", "/upload/brandproduct/editor/" + today + "/" + fileName);
		}

}