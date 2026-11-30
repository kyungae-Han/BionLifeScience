package com.dev.BionLifeScienceWeb.service.brand;

import com.dev.BionLifeScienceWeb.util.FileNames;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

import org.apache.commons.io.FileUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.ObjectUtils;
import org.springframework.web.multipart.MultipartFile;
import org.zeroturnaround.zip.ZipUtil;

import com.dev.BionLifeScienceWeb.model.brand.BrandProduct;
import com.dev.BionLifeScienceWeb.model.brand.BrandProductFile;
import com.dev.BionLifeScienceWeb.model.brand.BrandProductImage;
import com.dev.BionLifeScienceWeb.model.brand.BrandProductInfo;
import com.dev.BionLifeScienceWeb.model.brand.BrandProductSpec;
import com.dev.BionLifeScienceWeb.repository.brand.BrandProductFileRepository;
import com.dev.BionLifeScienceWeb.repository.brand.BrandProductImageRepository;
import com.dev.BionLifeScienceWeb.repository.brand.BrandProductInfoRepository;
import com.dev.BionLifeScienceWeb.repository.brand.BrandProductRepository;
import com.dev.BionLifeScienceWeb.repository.brand.BrandProductSpecRepository;

import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import java.util.List;
import java.util.Objects;


@Service
@RequiredArgsConstructor
public class BrandProductService {
	

	private final BrandProductRepository brandProductRepository;
	private final BrandProductFileRepository brandProductFileRepository;
	private final BrandProductImageRepository brandProductImageRepository;
	private final BrandProductSpecRepository brandProductSpecRepository;
	private final BrandProductInfoRepository brandProductInfoRepository;
	
	@Value("${spring.upload.env}")
	private String env;

	@Value("${spring.upload.path}")
	private String commonPath;

	public void excelInsert(
			BrandProduct product
			) {
				/*
				 * product.setTableImagePath("-"); product.setTableImageRoad("-");
				 * product.setTableImageName("-"); product.setSpecImageName("-");
				 * product.setSpecImagePath("-"); product.setSpecImageRoad("-");
				 */
		int index = 1;
		if(brandProductRepository.findFirstIndex().isPresent()) {
			index = brandProductRepository.findFirstIndex().get() + 1;
		}
		
		product.setBrandProductIndex(index);
		brandProductRepository.save(product);
	}
	
	public void zipProductInsert(
			MultipartFile file
			) throws IOException {
		
		String absolutePath = new File("").getAbsolutePath() + "\\";
		
		File exFile = new File(commonPath + "/brandproduct");
		if(exFile.exists() && exFile.isDirectory()) {
			FileUtils.cleanDirectory(exFile); 
			exFile.delete();
		}

		File zipFile = new File(commonPath + "/brandproduct");
		zipFile.createNewFile();
		FileOutputStream fos = new FileOutputStream(zipFile);
		fos.write(file.getBytes());
		fos.close();
		ZipUtil.explode(zipFile);
		
		for(File product : zipFile.listFiles()) {
			if(product.isDirectory() && !product.getName().equals("brand")) {
				String productCode = product.getName();
				if(product.listFiles().length > 0) {
					for(File sort : product.listFiles()) {
						if(sort.isDirectory()) {
							String fileType = sort.getName();
							switch(fileType) {
								case "slide" :{
									Optional<BrandProduct> p = brandProductRepository.findByBrandProductCode(productCode);
									
									if(product.listFiles().length>0 && product.listFiles()!=null) {
										for(File type : sort.listFiles()) {
											String fileName = type.getName();
											BrandProductImage f = new BrandProductImage();
											
											
											 f.setProduct(p.get());
												
												
											if(env.equals("local")) {
							                	f.setProductImagePath(absolutePath + commonPath + "/brandproduct/" + productCode + "/slide/" +  fileName);
											}else if(env.equals("prod")) {
												f.setProductImagePath(commonPath + "/brandproduct/" + productCode + "/slide/" +  fileName);
											}
											f.setProductImageRoad("/upload/brandproduct/" + productCode + "/slide/" + fileName );
							                f.setProductImageName(fileName);
							                brandProductImageRepository.save(f);
										}
									}
									break;
								}
								case "spec" :{
									for(File type : sort.listFiles()) {
										String fileName = type.getName();
										Optional<BrandProduct> p = brandProductRepository.findByBrandProductCode(productCode);
										p.ifPresent(np -> {
											np.setSpecImageName(fileName);
											np.setSpecImagePath(commonPath + "/brandproduct/" + productCode + "/spec/" + fileName);
											np.setSpecImageRoad("/upload/brandproduct/" + productCode + "/spec/" + fileName);
											brandProductRepository.save(np);
										});
									}
									
									break;
									
								}
								case "overview" :{
									for(File type : sort.listFiles()) {
										String fileName = type.getName();
										Optional<BrandProduct> p = brandProductRepository.findByBrandProductCode(productCode);
										p.ifPresent(np -> {
											np.setTableImageName(fileName);
											np.setTableImagePath(commonPath + "/brandproduct/" + productCode + "/overview/" + fileName);
											np.setTableImageRoad("/upload/brandproduct/" + productCode + "/overview/" + fileName);
											brandProductRepository.save(np);
										});
									}
									break;
								}
								case "files" :{
									Optional<BrandProduct> p = brandProductRepository.findByBrandProductCode(productCode);
									
									if(product.listFiles().length>0 && product.listFiles()!=null) {
										for(File type : sort.listFiles()) {
											String fileName = type.getName();
											BrandProductFile f = new BrandProductFile();
											
											 f.setProduct(p.get());
											
											if(env.equals("local")) {
							                	f.setProductFilePath(absolutePath + commonPath + "/brandproduct/" + productCode + "/files/" +  fileName);
											}else if(env.equals("prod")) {
												f.setProductFilePath(commonPath + "/brandproduct/" + productCode + "/files/" +  fileName);
											}
											f.setProductFileRoad("/upload/brandproduct/" + productCode + "/files/" + fileName);
							                f.setProductFileName(fileName);
							                f.setProductFileDate(new Date());
							                brandProductFileRepository.save(f);
										}
									}
									break;
								}
							}
							
						}
					}
				}
			}
		}
	}
	
	public void zipAddProductInsert(
			MultipartFile file
			) throws IOException {
		
		String absolutePath = new File("").getAbsolutePath() + "\\";
		
		File exFile = new File(commonPath + "/temp");
		if(exFile.exists() && exFile.isDirectory()) {
			FileUtils.cleanDirectory(exFile); 
			exFile.delete();
		}
		
		File zipFile = new File(commonPath + "/temp");
		zipFile.createNewFile();
		FileOutputStream fos = new FileOutputStream(zipFile);
		fos.write(file.getBytes());
		fos.close();
		ZipUtil.explode(zipFile);
		
		for(File product : zipFile.listFiles()) {
			if(product.isDirectory() && !product.getName().equals("brand")) {
				String productCode = product.getName();
				if(product.listFiles().length > 0) {
					for(File sort : product.listFiles()) {
						if(sort.isDirectory()) {
							String fileType = sort.getName();
							switch(fileType) {
								case "slide" :{
									Optional<BrandProduct> p = brandProductRepository.findByBrandProductCode(productCode);
									
									if(product.listFiles().length>0 && product.listFiles()!=null) {
										for(File type : sort.listFiles()) {
											String fileName = type.getName();
											BrandProductImage f = new BrandProductImage();
											
											 f.setProduct(p.get());
							        		
							        		
											if(env.equals("local")) {
							                	f.setProductImagePath(absolutePath + commonPath + "/brandproduct/" + productCode + "/slide/" +  fileName);
											}else if(env.equals("prod")) {
												f.setProductImagePath(commonPath + "/brandproduct/" + productCode + "/slide/" +  fileName);
											}
											f.setProductImageRoad("/upload/brandproduct/" + productCode + "/slide/" + fileName );
							                f.setProductImageName(fileName);
							                brandProductImageRepository.save(f);
										}
									}
									break;
								}
								case "spec" :{
									for(File type : sort.listFiles()) {
										String fileName = type.getName();
										Optional<BrandProduct> p = brandProductRepository.findByBrandProductCode(productCode);
										p.ifPresent(np -> {
											np.setSpecImageName(fileName);
											np.setSpecImagePath(commonPath + "/brandproduct/" + productCode + "/spec/" + fileName);
											np.setSpecImageRoad("/upload/brandproduct/" + productCode + "/spec/" + fileName);
											brandProductRepository.save(np);
										});
									}
									
									break;
									
								}
								case "overview" :{
									for(File type : sort.listFiles()) {
										String fileName = type.getName();
										Optional<BrandProduct> p = brandProductRepository.findByBrandProductCode(productCode);
										p.ifPresent(np -> {
											np.setTableImageName(fileName);
											np.setTableImagePath(commonPath + "/brandproduct/" + productCode + "/overview/" + fileName);
											np.setTableImageRoad("/upload/brandproduct/" + productCode + "/overview/" + fileName);
											brandProductRepository.save(np);
										});
									}
									break;
								}
								case "files" :{
									Optional<BrandProduct> p = brandProductRepository.findByBrandProductCode(productCode);
									
									if(product.listFiles().length>0 && product.listFiles()!=null) {
										for(File type : sort.listFiles()) {
											String fileName = type.getName();
											BrandProductFile f = new BrandProductFile();
											
											 f.setProduct(p.get());
							        		 
											if(env.equals("local")) {
							                	f.setProductFilePath(absolutePath + commonPath + "/brandproduct/" + productCode + "/files/" +  fileName);
											}else if(env.equals("prod")) {
												f.setProductFilePath(commonPath + "/brandproduct/" + productCode + "/files/" +  fileName);
											}
											f.setProductFileRoad("/upload/brandproduct/" + productCode + "/files/" + fileName);
							                f.setProductFileName(fileName);
							                f.setProductFileDate(new Date());
							                brandProductFileRepository.save(f);
										}
									}
									break;
								}
							}
							
						}
					}
				}
			}
		}
		for(File f : zipFile.listFiles()) {
			File to = new File(commonPath + "/brandproduct/" + f.getName());
			Files.move(f.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
		}
		
		if(exFile.exists() && exFile.isDirectory()) {
			FileUtils.cleanDirectory(exFile); 
			exFile.delete();
		}
	}
	
	
	public Boolean removeOverViewImage(
			Long id
			) {
		String overViewPath = brandProductRepository.findById(id).get().getTableImagePath();
		Boolean overResult = true;
		try {
			File overViewFile = new File(overViewPath);
			overResult = overViewFile.delete();
		}catch(Exception e) {
			System.out.println(e.getMessage());
		}
		
		return overResult;
	}
	
	public void deleteFiles(Long id) throws IOException {
		
		File folder = new File(commonPath + "/brandproduct/" + brandProductRepository.findById(id).get().getBrandProductCode());
		ExecutorService executorService = Executors.newCachedThreadPool();

		executorService.submit(() -> {
			try {
				FileUtils.cleanDirectory(folder); 
			} catch (Exception e) {
				System.out.println(e);
			}
		});
		executorService.submit(() -> {
			folder.delete();
		});
	}
	
	public Boolean removeSpecImage(
			Long id
			) {
		String specPath = brandProductRepository.findById(id).get().getSpecImagePath();
		Boolean specResult = true;
		try {
			File specFile = new File(specPath);
			specResult = specFile.delete();
			
		}catch(Exception e) {
			System.out.println(e.getMessage());
		}
		
		return specResult;
	}
	
	public BrandProduct productInsert(
			MultipartFile productOverviewImage, 
			MultipartFile productSpecImage,
			BrandProduct product) throws IllegalStateException, IOException {
		
		 if (product.getBrand() == null || product.getBigSort() == null) {
	        throw new IllegalArgumentException("브랜드와 대분류는 반드시 선택해야 합니다.");
	    }


		SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyy-MM-dd");
		String current_date = simpleDateFormat.format(new Date());
		String absolutePath = new File("").getAbsolutePath() + "\\";
		int leftLimit = 48; // numeral '0'
		int rightLimit = 122; // letter 'z'
		int targetStringLength = 10;
		Random random = new Random();

		String generatedString = random.ints(leftLimit, rightLimit + 1)
				.filter(i -> (i <= 57 || i >= 65) && (i <= 90 || i >= 97)).limit(targetStringLength)
				.collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append).toString();
		String productCode = generatedString + "_" + current_date;
		
		
		String overviewPath = commonPath + "/brandproduct/" + productCode + "/overview";
		String overviewRoad = "/upload/brandproduct/" + productCode + "/overview";
		File overviewFileFolder = new File(overviewPath);

		if (!overviewFileFolder.exists()) {
			overviewFileFolder.mkdirs();
		}
		
		String overviewContentType = productOverviewImage.getContentType();
		// 확장자 명 NULL 검증
		if (ObjectUtils.isEmpty(overviewContentType)) {
			return null;
		} 
		
		// 상세페이지는 편집기로 넣는다. 등록 화면에서 이미지 칸이 빠졌으므로
		// 이 파일은 안 올라오는 게 정상이다. 예전 방식으로 올라올 때만 받아 둔다.
		boolean hasSpecImage = productSpecImage != null
				&& !productSpecImage.isEmpty()
				&& !ObjectUtils.isEmpty(productSpecImage.getContentType());
		
		String specPath = commonPath + "/brandproduct/" + productCode +  "/spec"; 
		String specRoad = "/upload/brandproduct/" + productCode +  "/spec"; 

		String overviewFileName = generatedString + FileNames.ext(productOverviewImage.getOriginalFilename());

		int index = 1;
		if(brandProductRepository.findFirstIndex().isPresent()) {
			index = brandProductRepository.findFirstIndex().get() + 1;
		}
		product.setBrandProductIndex(index);
		
		if (env.equals("local")) {
			overviewFileFolder = new File(absolutePath + overviewPath + "/" + overviewFileName);
		} else if (env.equals("prod")) {
			overviewFileFolder = new File(overviewPath + "/" + overviewFileName);
		}

		productOverviewImage.transferTo(overviewFileFolder);
		
		if (hasSpecImage) {
			File specFileFolder = new File(specPath);
			if (!specFileFolder.exists()) {
				specFileFolder.mkdirs();
			}
			
			String specFileName = generatedString + FileNames.ext(productSpecImage.getOriginalFilename());
			File specDest = env.equals("local")
					? new File(absolutePath + specPath + "/" + specFileName)
					: new File(specPath + "/" + specFileName);
			
			productSpecImage.transferTo(specDest);
			product.setSpecImageName(specFileName);
			product.setSpecImagePath(specPath + "/" + specFileName);
			product.setSpecImageRoad(specRoad + "/" + specFileName);
		}
		
		product.setBrandProductCode(productCode);
		product.setTableImagePath(overviewPath + "/" + overviewFileName);
		product.setTableImageRoad(overviewRoad + "/" + overviewFileName);
		product.setTableImageName(overviewFileName);
		
		String subContent = product.getProductSubContent();
		if (subContent != null) {
			if(!subContent.contains("<br>")) {
				subContent = subContent.replace("\n", "<br>");
			}
		}
		product.setProductSubContent(subContent);

		return brandProductRepository.save(product);

	}

	public String productUpdate(
	        MultipartFile productOverviewImage,
	        MultipartFile productSpecImage,
	        BrandProduct product
	) throws IllegalStateException, IOException {

	    String absolutePath = new File("").getAbsolutePath() + "\\";

	    int leftLimit = 48; // numeral '0'
	    int rightLimit = 122; // letter 'z'
	    int targetStringLength = 10;
	    Random random = new Random();

	    BrandProduct saved = brandProductRepository.findById(product.getId())
	            .orElseThrow(() -> new IllegalArgumentException("해당 제품이 존재하지 않습니다. id=" + product.getId()));

	    // =========================
	    // Overview 이미지 업데이트
	    // =========================
	    if (productOverviewImage != null && !productOverviewImage.isEmpty()) {
	        String generatedString = random.ints(leftLimit, rightLimit + 1)
	                .filter(i -> (i <= 57 || i >= 65) && (i <= 90 || i >= 97))
	                .limit(targetStringLength)
	                .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append)
	                .toString();

	        String overviewPath = commonPath + "/brandproduct/" + saved.getBrandProductCode() + "/overview";
	        String overviewRoad = "/upload/brandproduct/" + saved.getBrandProductCode() + "/overview";

	        File overviewDir = new File(overviewPath);
	        if (!overviewDir.exists()) {
	            overviewDir.mkdirs();
	        }

	        String overviewFileName = generatedString + FileNames.ext(productOverviewImage.getOriginalFilename());

	        File dest = env.equals("local")
	                ? new File(absolutePath + overviewPath + "/" + overviewFileName)
	                : new File(overviewPath + "/" + overviewFileName);

	        productOverviewImage.transferTo(dest);

	        saved.setTableImagePath(overviewPath + "/" + overviewFileName);
	        saved.setTableImageRoad(overviewRoad + "/" + overviewFileName);
	        saved.setTableImageName(overviewFileName);
	    }

	    // =========================
	    // Spec 이미지 업데이트
	    // =========================
	    if (productSpecImage != null && !productSpecImage.isEmpty()) {
	        String generatedString = random.ints(leftLimit, rightLimit + 1)
	                .filter(i -> (i <= 57 || i >= 65) && (i <= 90 || i >= 97))
	                .limit(targetStringLength)
	                .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append)
	                .toString();

	        String specPath = commonPath + "/brandproduct/" + saved.getBrandProductCode() + "/spec";
	        String specRoad = "/upload/brandproduct/" + saved.getBrandProductCode() + "/spec";

	        File specDir = new File(specPath);
	        if (!specDir.exists()) {
	            specDir.mkdirs();
	        }

	        String specFileName = generatedString + FileNames.ext(productSpecImage.getOriginalFilename());

	        File dest = env.equals("local")
	                ? new File(absolutePath + specPath + "/" + specFileName)
	                : new File(specPath + "/" + specFileName);

	        productSpecImage.transferTo(dest);

	        saved.setSpecImagePath(specPath + "/" + specFileName);
	        saved.setSpecImageRoad(specRoad + "/" + specFileName);
	        saved.setSpecImageName(specFileName);
	    }

	    // =========================
	    // 나머지 필드 업데이트
	    // =========================
	    saved.setBrand(product.getBrand());
	    saved.setBigSort(product.getBigSort());
	    saved.setMiddleSort(product.getMiddleSort());
	    saved.setSmallSort(product.getSmallSort());

	    saved.setSubject(product.getSubject());
	    saved.setSubjectEn(product.getSubjectEn());
	    saved.setContent(product.getContent());
	    saved.setContentEn(product.getContentEn());
	    
	    String subContent = product.getProductSubContent();
	    
	    if (subContent != null) {
	        subContent = subContent.replace("\n", "<br>");
	    }
	    saved.setProductSubContent(subContent);
	    
	    String subContentEn = product.getProductSubContentEn();
	    if (subContentEn != null) {
	        subContentEn = subContentEn.replace("\n", "<br>");
	    }
	    saved.setProductSubContentEn(subContentEn);
	    
	    // 상세페이지 본문(편집기)과 검색키워드
	    saved.setDetailContent(product.getDetailContent());
	    saved.setDetailContentEn(product.getDetailContentEn());
	    saved.setSearchKeyword(product.getSearchKeyword());
	    
	    saved.setSign(product.getSign());
	    
	    
	    if (product.getSpecs() != null && !product.getSpecs().isEmpty()) {
	        saveSpecsWithOrder(product.getId(), product.getSpecs());
	    }
	    
	    
	    if (product.getInfos() != null) {
	        List<BrandProductInfo> existingInfos = brandProductInfoRepository.findAllByProduct(saved);

	        Set<Long> incomingIds = product.getInfos().stream()
	                .map(BrandProductInfo::getId)
	                .filter(Objects::nonNull)
	                .collect(Collectors.toSet());

	        // 3️⃣ DB에 있는데 요청에는 없는 항목 → 삭제
	        for (BrandProductInfo existing : existingInfos) {
	            if (existing.getId() != null && !incomingIds.contains(existing.getId())) {
	                brandProductInfoRepository.delete(existing);
	            }
	        }

	        // 4️⃣ 요청 리스트 처리 (추가 / 수정)
	        for (BrandProductInfo info : product.getInfos()) {
	            // 새 항목 (id 없음)
	            if (info.getId() == null) {
	                if (info.getProductInfoText() != null && !info.getProductInfoText().isBlank()) {
	                    info.setProduct(saved);
	                    brandProductInfoRepository.save(info);
	                }
	            } 
	            // 기존 항목 (id 있음 → 수정)
	            else {
	                BrandProductInfo existing = brandProductInfoRepository.findById(info.getId())
	                        .orElse(null);
	                if (existing != null) {
	                    existing.setProductInfoText(info.getProductInfoText());
	                    existing.setProductInfoTextEn(info.getProductInfoTextEn());
	                    brandProductInfoRepository.save(existing);
	                }
	            }
	        }
	    }
	    

	    brandProductRepository.save(saved);

	    return "success";
	}
	
	public String productOverview(
			MultipartFile productOverviewImage, 
			BrandProduct product)
			throws IllegalStateException, IOException {
		String absolutePath = new File("").getAbsolutePath() + "\\";

		int leftLimit = 48; // numeral '0'
		int rightLimit = 122; // letter 'z'
		int targetStringLength = 10;
		Random random = new Random();

		if (!productOverviewImage.isEmpty()) {
			String generatedString = random.ints(leftLimit, rightLimit + 1)
					.filter(i -> (i <= 57 || i >= 65) && (i <= 90 || i >= 97)).limit(targetStringLength)
					.collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append).toString();
			File exOverViewFile = new File(brandProductRepository.findById(product.getId()).get().getTableImagePath());
			exOverViewFile.delete();
			
			String overviewPath = commonPath + "/brandproduct/" + product.getBrandProductCode() + "/overview";
			String overviewRoad = "/upload/brandproduct/" + product.getBrandProductCode() + "/overview";
			
			File overviewFileFolder = new File(overviewPath);

			if (!overviewFileFolder.exists()) {
				overviewFileFolder.mkdirs();
			}

			String overviewContentType = productOverviewImage.getContentType();
			
			// 확장자 명 NULL 검증
			if (ObjectUtils.isEmpty(overviewContentType)) {
				return "NONE";
			}

			String overviewFileName = generatedString + FileNames.ext(productOverviewImage.getOriginalFilename());
			if (env.equals("local")) {
				overviewFileFolder = new File(absolutePath + overviewPath + "/" + overviewFileName);
			} else if (env.equals("prod")) {
				overviewFileFolder = new File(overviewPath + "/" + overviewFileName);
			}

			productOverviewImage.transferTo(overviewFileFolder);
			brandProductRepository.findById(product.getId()).ifPresent(s -> {
				s.setTableImagePath(overviewPath + "/" + overviewFileName);
				s.setTableImageRoad(overviewRoad + "/" + overviewFileName);
				s.setTableImageName(overviewFileName);
				brandProductRepository.save(s);
			});
		}

		return "success";

	}
	
	public String productSpec(
			MultipartFile productSpecImage, 
			BrandProduct product)
			throws IllegalStateException, IOException {
		String absolutePath = new File("").getAbsolutePath() + "\\";

		int leftLimit = 48; // numeral '0'
		int rightLimit = 122; // letter 'z'
		int targetStringLength = 10;
		Random random = new Random();

		if (!productSpecImage.isEmpty()) {
			File exSpecFile = new File(brandProductRepository.findById(product.getId()).get().getSpecImagePath());
			exSpecFile.delete();
			String generatedString = random.ints(leftLimit, rightLimit + 1)
					.filter(i -> (i <= 57 || i >= 65) && (i <= 90 || i >= 97)).limit(targetStringLength)
					.collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append).toString();
			
			String specPath = commonPath + "/brandproduct/" + product.getBrandProductCode() + "/spec" ;
			String specRoad = "/upload/brandproduct/" + product.getBrandProductCode()+ "/spec" ;
			
			File specFileFolder = new File(specPath);

			if (!specFileFolder.exists()) {
				specFileFolder.mkdirs();
			}

			String specContentType = productSpecImage.getContentType();
			// 확장자 명 NULL 검증
			if (ObjectUtils.isEmpty(specContentType)) {
				return "NONE";
			}

			String specFileName = generatedString + FileNames.ext(productSpecImage.getOriginalFilename());

			if (env.equals("local")) {
				specFileFolder = new File(absolutePath + specPath + "/" + specFileName);
			} else if (env.equals("prod")) {
				specFileFolder = new File(specPath + "/" + specFileName);
			}
			productSpecImage.transferTo(specFileFolder);
			brandProductRepository.findById(product.getId()).ifPresent(s -> {
				s.setSpecImageName(specFileName);
				s.setSpecImagePath(specPath + "/" + specFileName);
				s.setSpecImageRoad(specRoad + "/" + specFileName);
				brandProductRepository.save(s);
			});

		}

		return "success";
	}
	
	@Transactional
	public void saveSpecsWithOrder(Long productId, List<BrandProductSpec> specs) {
	    BrandProduct persisted = brandProductRepository.findById(productId)
	        .orElseThrow(() -> new IllegalArgumentException("해당 제품이 존재하지 않습니다."));

	    if (specs == null) return;

	    for (BrandProductSpec s : specs) {
	        // 화면에서 줄을 지우면 specs[i] 번호에 구멍이 생길 수 있다.
	        // 그때 스프링이 빈 칸을 하나 만들어 넘기는데, 그대로 저장하면
	        // 내용 없는 행을 새로 넣으려다 DB 제약에 걸려 저장 전체가 깨진다.
	        // 아이디도 내용도 없는 줄은 건너뛴다. 기존 줄(아이디 있음)은 그대로 둔다.
	        if (s == null) continue;
	        if (s.getId() == null
	                && isBlank(s.getProductSpecSubject())
	                && isBlank(s.getProductSpecContent())) {
	            continue;
	        }
	        if (s.getId() != null) {
	            brandProductSpecRepository.findById(s.getId()).ifPresent(existing -> {
	                existing.setSpecOrder(s.getSpecOrder());
	                existing.setProductSpecSubject(s.getProductSpecSubject());
	                existing.setProductSpecContent(s.getProductSpecContent());
	                existing.setProductSpecSubjectEn(s.getProductSpecSubjectEn());
	                existing.setProductSpecContentEn(s.getProductSpecContentEn());
	                brandProductSpecRepository.save(existing);
	            });
	        } else {
	            s.setProduct(persisted);
	            brandProductSpecRepository.save(s);
	        }
	    }
	}
	
	

	private boolean isBlank(String v) {
		return v == null || v.trim().isEmpty();
	}

	@Transactional
	public void deleteSpecById(Long id) {
	    brandProductSpecRepository.findById(id).ifPresent(spec -> {
	        System.out.println("❌ 스펙 삭제됨: " + id + " (" + spec.getProductSpecSubject() + ")");
	        brandProductSpecRepository.delete(spec);
	    });
	}

}
