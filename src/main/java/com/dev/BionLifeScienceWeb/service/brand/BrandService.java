package com.dev.BionLifeScienceWeb.service.brand;

import com.dev.BionLifeScienceWeb.util.FileNames;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.dev.BionLifeScienceWeb.controller.api.SummernoteImageProcessor;
import com.dev.BionLifeScienceWeb.model.brand.Brand;
import com.dev.BionLifeScienceWeb.repository.brand.BrandRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class BrandService {

	private final BrandRepository brandRepository;
	private final SummernoteImageProcessor summernoteImageProcessor;
	
	@Value("${spring.upload.env}")
	private String env;

	
	@Value("${spring.upload.path}")
	private String commonPath;
	
	private static final String DATE_FMT = "yyyy-MM-dd";
	private String today() {
	    return new SimpleDateFormat(DATE_FMT).format(new Date());
	}
	
	public String uploadEditorImage(MultipartFile file) throws IOException {
	    String today = today();

	    String dirPath;
	    String webPath = "/administration/brand/editor/" + today;

	    dirPath = commonPath + "/brand/editor/" + today;

	    File dir = new File(dirPath);
	    if (!dir.exists()) dir.mkdirs();

	    String fileName = UUID.randomUUID() + FileNames.ext(file.getOriginalFilename());
	    File dest = new File(dir, fileName);
	    file.transferTo(dest);

	    return webPath + "/" + fileName;
	}
	
	public void applyLogo(Brand brand, MultipartFile brandImage) throws IOException {
		if (brandImage == null || brandImage.isEmpty()) return;
		
		FileMeta m = storeFile("brand", brandImage);
		brand.setImagePath(m.path);
        brand.setImageRoad(m.road);
        brand.setImageName(m.name);
		
	}
	
	public void applyVisual(Brand brand, MultipartFile visualImage) throws IOException {
	    if (visualImage == null || visualImage.isEmpty()) return;
	    
	    
	    System.out.println("업데이트 visualPath = " + brand.getVisualPath());
	    
	    FileMeta m = storeFileVisual(visualImage);
	    brand.setVisualPath(m.path);
	    brand.setVisualRoad(m.road);
	    brand.setVisualName(m.name);
	}
	 
 	@lombok.AllArgsConstructor
    @lombok.Getter
    private static class FileMeta {
        private String path;  // 물리 경로(DB)
        private String road;  // 웹 경로
        private String name;  // 파일명
    }

 	
 	
    private FileMeta storeFile(String subdir, MultipartFile file) throws IOException {
        String today = today();
        String dirPath = commonPath + "/" + subdir + "/" + today;       // 물리
        String webRoad = "/upload/" + subdir + "/" + today;     // 웹

        String fileName = randomKey(10) + FileNames.ext(file.getOriginalFilename());

        java.io.File dir = env.equals("local")
                ? new java.io.File(new java.io.File("").getAbsolutePath() + java.io.File.separator + dirPath)
                : new java.io.File(dirPath);
        if (!dir.exists()) dir.mkdirs();

        java.io.File dest = new java.io.File(dir, fileName);
        file.transferTo(dest);

        return new FileMeta(dirPath + "/" + fileName, webRoad + "/" + fileName, fileName);
    }
    
    
    private FileMeta storeFileVisual(MultipartFile file) throws IOException {
        String today = today();
        String dirPath = commonPath + "/brand/" + today + "/visual";   // 물리
        String webRoad = "/upload/brand/" + today + "/visual"; // 웹

        String fileName = randomKey(10) + FileNames.ext(file.getOriginalFilename());

        java.io.File dir = env.equals("local")
                ? new java.io.File(new java.io.File("").getAbsolutePath() + java.io.File.separator + dirPath)
                : new java.io.File(dirPath);
        if (!dir.exists()) dir.mkdirs();

        java.io.File dest = new java.io.File(dir, fileName);
        file.transferTo(dest);

        return new FileMeta(dirPath + "/" + fileName, webRoad + "/" + fileName, fileName);
    }

    private String randomKey(int n) {
        java.util.Random r = new java.util.Random();
        StringBuilder sb = new StringBuilder();
        while (sb.length() < n) {
            int c = r.nextInt(75) + 48; // 48~122
            if ((c <= 57 || c >= 65) && (c <= 90 || c >= 97)) sb.append((char) c);
        }
        return sb.toString();
    }
	
    public void brandInsert(
            MultipartFile brandImage,
            MultipartFile visualImage,
            MultipartFile brandFooterImage,
            Brand brand
    ) throws IOException {

        // brandIndex 세팅 (필요 없으면 제거 가능)
        int index = 1;
        if (brandRepository.findFirstIndex().isPresent()) {
            index = brandRepository.findFirstIndex().get() + 1;
        }
        
        
        if (brand.getDesc() != null && !brand.getDesc().isBlank()) {
            System.out.println("before base64 = " + brand.getDesc().contains("data:image"));
            brand.setDesc(summernoteImageProcessor.processEditorImages(brand.getDesc(), "brand"));
            System.out.println("after base64 = " + brand.getDesc().contains("data:image"));
        }
        
        if (brand.getDescEn() != null && !brand.getDescEn().isBlank()) {
            brand.setDescEn(summernoteImageProcessor.processEditorImages(brand.getDescEn(), "brand"));
        }
        
        brand.setBrandIndex(index);

        // 로고 파일 처리
        applyLogo(brand, brandImage);

        // 비주얼 파일 처리
        applyVisual(brand, visualImage);
        
        applyFooter(brand, brandFooterImage);

        // 최종 저장
        brandRepository.save(brand);
    }
	
    
	public void brandUpdate(
			  MultipartFile brandImage,
	          MultipartFile visualImage,
	          MultipartFile brandFooterImage,
	          Brand brand
			) throws IllegalStateException, IOException {
		
		
		brandRepository.findById(brand.getId()).ifPresent(b -> {
	        b.setName(brand.getName());
	        b.setNameEn(brand.getNameEn());
	        b.setContent(brand.getContent());
	        b.setContentEn(brand.getContentEn());
	        b.setType(brand.getType());

	        try {
	            // 로고 파일 있으면 교체
	        	
		        	if (brand.getDesc() != null && !brand.getDesc().isBlank()) {
		        	    System.out.println("before base64 = " + brand.getDesc().contains("data:image"));
		        	    b.setDesc(summernoteImageProcessor.processEditorImages(brand.getDesc(), "brand"));
		        	    System.out.println("after base64 = " + b.getDesc().contains("data:image"));
		        	} else {
		        	    b.setDesc(brand.getDesc());
		        	}
	        	
		        	// 영문 상세 설명도 같은 처리를 한다. 붙여넣은 이미지를 파일로 바꿔 저장한다
		        	if (brand.getDescEn() != null && !brand.getDescEn().isBlank()) {
		        	    b.setDescEn(summernoteImageProcessor.processEditorImages(brand.getDescEn(), "brand"));
		        	} else {
		        	    b.setDescEn(brand.getDescEn());
		        	}
	        	
	            if (brandImage != null && !brandImage.isEmpty()) {
	                applyLogo(b, brandImage);
	            }

	            // 비주얼 파일 있으면 교체
	            if (visualImage != null && !visualImage.isEmpty()) {
	                applyVisual(b, visualImage);
	            }
	            
	            // ✅ footer 파일 교체 (추가)
	            if (brandFooterImage != null && !brandFooterImage.isEmpty()) {
	                applyFooter(b, brandFooterImage);
	            }
	        } catch (IOException e) {
	            throw new RuntimeException(e);
	        }

	        brandRepository.save(b);
	    });
		
	}
	
	
	public void applyFooter(Brand brand, MultipartFile brandFooterImage) throws IOException {
	    if (brandFooterImage == null || brandFooterImage.isEmpty()) return;

	    String today = today();
	    String dirPath = commonPath + "/brand/footer/" + today;
	    String webRoad = "/administration/brand/footer/" + today;

	    String fileName = randomKey(10) + FileNames.ext(brandFooterImage.getOriginalFilename());
	    
	    File dir;
	    if ("local".equalsIgnoreCase(env)) {
	        // System.getProperty("user.dir") = 현재 프로젝트 루트 경로
	        dir = new File(System.getProperty("user.dir"), dirPath);
	    } else {
	        // 운영 서버에서는 commonPath가 절대경로이므로 그대로 사용
	        dir = new File(dirPath);
	    }


	    if (!dir.exists()) dir.mkdirs();

	    // ✅ 파일명 및 저장
	    File dest = new File(dir, fileName);
	    brandFooterImage.transferTo(dest);
	    
	    
	    String normalizedPath = dirPath.replace("\\", "/") + "/" + fileName;

	    // ✅ DB 저장용 정보 설정
	    brand.setBrandFooterImagePath(normalizedPath); // 실제 물리 경로
	    brand.setBrandFooterImageRoad(webRoad + "/" + fileName);              // 웹 접근 경로
	    brand.setBrandFooterImageName(fileName);
	}
	
	
	public Brand findById(Long id) {
        return brandRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("브랜드를 찾을 수 없습니다. id=" + id));
    }
	

}



















