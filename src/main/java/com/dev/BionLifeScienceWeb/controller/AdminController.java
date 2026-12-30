package com.dev.BionLifeScienceWeb.controller;

import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.dev.BionLifeScienceWeb.repository.page.PageGroupRepository;
import com.dev.BionLifeScienceWeb.dto.NavMenuForm;
import com.dev.BionLifeScienceWeb.util.AdminId;
import com.dev.BionLifeScienceWeb.service.NavMenuService;
import com.dev.BionLifeScienceWeb.controller.api.SummernoteImageProcessor;
import com.dev.BionLifeScienceWeb.model.AdminMenu;
import com.dev.BionLifeScienceWeb.model.AllowedEmailAddress;
import com.dev.BionLifeScienceWeb.model.AllowedEmailTld;
import com.dev.BionLifeScienceWeb.model.Client;
import com.dev.BionLifeScienceWeb.model.CompanyEmail;
import com.dev.BionLifeScienceWeb.model.CompanyInfo;
import com.dev.BionLifeScienceWeb.model.HistoryContent;
import com.dev.BionLifeScienceWeb.model.HistorySubject;
import com.dev.BionLifeScienceWeb.model.Member;
import com.dev.BionLifeScienceWeb.model.MemberAccount;
import com.dev.BionLifeScienceWeb.model.Notice;
import com.dev.BionLifeScienceWeb.model.NoticeSubject;
import com.dev.BionLifeScienceWeb.model.page.PageContent;
import com.dev.BionLifeScienceWeb.model.page.PageGroup;
import com.dev.BionLifeScienceWeb.repository.AllowedEmailAddressRepository;
import com.dev.BionLifeScienceWeb.repository.AllowedEmailTldRepository;
import com.dev.BionLifeScienceWeb.repository.ClientRepository;
import com.dev.BionLifeScienceWeb.repository.CompanyEmailRepository;
import com.dev.BionLifeScienceWeb.repository.CompanyInfoRepository;
import com.dev.BionLifeScienceWeb.repository.HistoryContentRepository;
import com.dev.BionLifeScienceWeb.repository.HistorySubjectRepository;
import com.dev.BionLifeScienceWeb.repository.MemberRepository;
import com.dev.BionLifeScienceWeb.repository.NoticeRepository;
import com.dev.BionLifeScienceWeb.repository.NoticeSubjectRepository;
import com.dev.BionLifeScienceWeb.service.ClientService;
import com.dev.BionLifeScienceWeb.service.CompanyInfoService;
import com.dev.BionLifeScienceWeb.service.MemberService;
import com.dev.BionLifeScienceWeb.service.NoticeService;
import com.dev.BionLifeScienceWeb.service.member.AdminMenuAccess;
import com.dev.BionLifeScienceWeb.service.page.PageContentAdminService;
import com.dev.BionLifeScienceWeb.service.page.PageGroupAdminService;
import com.dev.BionLifeScienceWeb.utils.PasswordEncoding;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Controller
@RequestMapping("/admin")
@RequiredArgsConstructor
public class AdminController {
	private final SummernoteImageProcessor imageProcessor;
	private final AllowedEmailTldRepository allowedEmailTldRepository;
	private final AllowedEmailAddressRepository allowedEmailAddressRepository;
	private final HistorySubjectRepository historySubjectRepository;
	private final HistoryContentRepository historyContentRepository;
	private final CompanyInfoRepository companyInfoRepository;
	private final CompanyEmailRepository companyEmailRepository;
	private final ClientRepository clientRepository;
	private final NoticeSubjectRepository noticeSubjectRepository;
	private final NoticeRepository noticeRepository;
	private final ClientService clientService;
	private final CompanyInfoService companyInfoService;
	private final NoticeService noticeService;
	private final MemberService memberService;
	private final PageContentAdminService pageContentAdminService;
	private final PageGroupAdminService pageGroupAdminService;
	private final NavMenuService navMenuService;
	private final PageGroupRepository pageGroupRepository;
	
	
	private final MemberRepository memberRepository;
	private final AdminMenuAccess adminMenuAccess;
	private final PasswordEncoding passwordEncoder;
	
	//******************************어드민메인
	
	@RequestMapping(
		    value = {"/index", "", "/clientManager"},
		    method = {RequestMethod.GET, RequestMethod.POST}
		)
	public String adminIndex(
			Model model,
			@PageableDefault(size = 10) Pageable pageable,
			@RequestParam(required = false) String searchType,
			@RequestParam(required = false) String businessWord, 
			@RequestParam(required = false) String searchWord,
			@RequestParam(required = false) String startDate, 
			@RequestParam(required = false) String endDate
			) throws ParseException {
		
		Page<Client> clients = null;
		if(searchType==null || "none".equals(searchType)) {
			clients = clientRepository.findAllByOrderByJoindateDesc(pageable);
		}else if("name".equals(searchType)) {
			if("".equals(searchWord)) {
				clients = clientRepository.findAllByOrderByJoindateDesc(pageable);
			}else {
				clients = clientRepository.findAllByNameOrderByJoindateDesc(pageable, searchWord);
			}
		}else if("phone".equals(searchType)) {
			if("".equals(searchWord)) {
				clients = clientRepository.findAllByOrderByJoindateDesc(pageable);
			}else {
				clients = clientRepository.findAllByPhoneOrderByJoindateDesc(pageable, searchWord);
			}
		}else if("email".equals(searchType)) {
			if("".equals(searchWord)) {
				clients = clientRepository.findAllByOrderByJoindateDesc(pageable);
			}else {
				clients = clientRepository.findAllByEmailOrderByJoindateDesc(pageable, searchWord);
			}
		}else if("business".equals(searchType)) {
			clients = clientRepository.findAllByCompanyOrderByJoindateDesc(pageable, businessWord);
		}else if("spam".equals(searchType)) {
			clients = clientRepository.findAllBySpamYnOrderByJoindateDesc(pageable, "Y");
		}else if("period".equals(searchType)) {
			clients = clientService.findByDate(pageable, startDate, endDate);
		}else {
			clients = clientRepository.findAllByOrderByJoindateDesc(pageable);
		}
		
		int startPage = Math.max(1, clients.getPageable().getPageNumber() - 4);
		int endPage = Math.min(clients.getTotalPages(), clients.getPageable().getPageNumber() + 4);
		model.addAttribute("clients", clients);
		model.addAttribute("startPage", startPage);
		model.addAttribute("endPage", endPage);
		model.addAttribute("searchType", searchType);

		return "admin/index";
	}
	
	
	//******************************사용자관리
	@GetMapping("/clientDetail/{id}")
	public String clientDetail(
			@PathVariable Long id,
			Model model
			) {
		
		model.addAttribute("client", clientRepository.findById(id).get());
		return "admin/clientDetail";
	}
	
	@RequestMapping(value = "/fileDownload/{id}",
		    method = {RequestMethod.GET, RequestMethod.POST}
	)
	public ResponseEntity<Object> download(
			@PathVariable Long id
			) throws UnsupportedEncodingException{
		String path = "";
		String fileName = "";
		if(clientRepository.findById(id).isPresent()) {
			path = clientRepository.findById(id).get().getFilepath();
			fileName = clientRepository.findById(id).get().getFilename();
			fileName = URLEncoder.encode(fileName, "UTF-8");
		}
		
		try {
			Path filePath = Paths.get(path);
			Resource resource = new InputStreamResource(Files.newInputStream(filePath)); // 파일 resource 얻기
			
			HttpHeaders headers = new HttpHeaders();
			headers.setContentDisposition(ContentDisposition.builder("attachment").filename(fileName).build());  // 다운로드 되거나 로컬에 저장되는 용도로 쓰이는지를 알려주는 헤더
			
			return new ResponseEntity<Object>(resource, headers, HttpStatus.OK);
		} catch(Exception e) {
			return new ResponseEntity<Object>(null, HttpStatus.CONFLICT);
		}
	}
	
	
	//******************************어드민 로그인
	@GetMapping("/memberLoginForm")
	public String memberLoginForm() {
		
		return "admin/login";
	}
	
	@GetMapping("/memberEdit/{id}")
	public String memberEdit(@PathVariable Long id, Model model) {
	    Member member = memberRepository.findById(id).orElseThrow(() ->
	        new IllegalArgumentException("회원 정보를 찾을 수 없습니다."));
	    model.addAttribute("member", member);
	    model.addAttribute("menus", AdminMenu.values());
	    model.addAttribute("grantedCodes", memberService.menuCodesOf(id));
	    return "admin/memberInsert"; // 같은 폼 재사용
	}
	
	@PostMapping("/memberUpdate")
	public String memberUpdate(@ModelAttribute Member member,
	                           @RequestParam(value = "menus", required = false) List<String> menus,
	                           RedirectAttributes ra) {
	    try {
	        memberService.updateMember(member, menus, adminMenuAccess.currentMemberId());
	        ra.addFlashAttribute("msg", "계정이 수정되었습니다.");
	        return "redirect:/admin/memberList";
	    } catch (IllegalStateException e) {
	        ra.addFlashAttribute("msg", e.getMessage());
	        return "redirect:/admin/memberEdit/" + member.getId();
	    }
	}

	
	@GetMapping("/passwordForm")
	public String passwordForm() {
	    return "admin/passwordForm";
	}

	@PostMapping("/passwordUpdate")
	public String updatePassword(@RequestParam String oldPwd,
	                             @RequestParam String newPwd) {

	    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
	    Object principal = authentication.getPrincipal();

	    Member member = null;

	    if (principal instanceof MemberAccount) {
	        member = ((MemberAccount) principal).getMember();
	    } else if (principal instanceof Member) {
	        // 혹시 Member 자체로 로드되었을 경우 fallback
	        member = (Member) principal;
	    } else {
	        return "redirect:/memberLoginForm?error=principal";
	    }

	    Member dbMember = memberRepository.findById(member.getId()).orElse(null);
	    if (dbMember == null) {
	        return "redirect:/admin/passwordForm?error=db";
	    }

	    if (!passwordEncoder.matches(oldPwd, dbMember.getPassword())) {
	        return "redirect:/admin/passwordForm?error=wrong";
	    }

	    dbMember.setPassword(passwordEncoder.encode(newPwd));
	    memberRepository.save(dbMember);

	    SecurityContextHolder.clearContext();
	    return "redirect:/memberLoginForm?passwordChanged";
	}
	
	
	//******************************연혁관리
	@GetMapping("/historyManager")
	public String historyManager(
			Model model
			){
		
		List<HistorySubject> subject = historySubjectRepository.findAllByOrderByStartDesc();
		for(HistorySubject s : subject) {
			s.setContents(historyContentRepository.findAllBySubjectIdOrderByDateDesc(s.getId()));
		}
		model.addAttribute("list",subject);
		return "admin/historyManager";
	}
	
	@PostMapping("/historySubjectInsert")
	public String historySubjectInsert(
			HistorySubject historySubject,
			Model model
			) {
		
		historySubjectRepository.save(historySubject);
		List<HistorySubject> subject = historySubjectRepository.findAllByOrderByStartDesc();
		for(HistorySubject s : subject) {
			s.setContents(historyContentRepository.findAllBySubjectIdOrderByDateDesc(s.getId()));
		}
		model.addAttribute("list",subject);
		
		return "admin/historyManager :: #history-subject-wrap";
	}
	
	@PostMapping("/historyContentInsert")
	public String historyContentInsert(
			HistoryContent historyContent,
			String dateString,
			Model model
			) throws ParseException {
		
		SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd");
		Date date = format.parse(dateString);
		historyContent.setDate(date);
		historyContent.setHistoryDate(dateString);
		historyContent.setSubjectId(historyContent.getSubjectId());
		// 영문 빈 칸은 null 로 둔다. 빈 문자열이 들어가면 @enText.pick 이 한글로 안 떨어진다
		if (historyContent.getContentSubjectEn() != null && historyContent.getContentSubjectEn().isBlank()) {
			historyContent.setContentSubjectEn(null);
		}
		historyContentRepository.save(historyContent);
		
		List<HistorySubject> subject = historySubjectRepository.findAllByOrderByStartDesc();
		for(HistorySubject s : subject) {
			s.setContents(historyContentRepository.findAllBySubjectIdOrderByDateDesc(s.getId()));
		}
		model.addAttribute("list",subject);
		
		return "admin/historyManager :: #history-subject-wrap";
		
	}
	
	/**
	 * 연혁 한 건을 고친다. 내용(한글·영문)과 날짜를 바꾼다.
	 *
	 * 등록과 달리 새로 만들지 않고 있는 것을 찾아 고친다.
	 * 영문은 비워 둘 수 있다. 비우면 영문 화면에서 한글이 그대로 나간다.
	 */
	@PostMapping("/historyContentUpdate")
	public String historyContentUpdate(
			Long id,
			String contentSubject,
			String contentSubjectEn,
			String dateString,
			Model model
			) throws ParseException {

		HistoryContent saved = historyContentRepository.findById(id).orElse(null);
		if (saved != null) {
			saved.setContentSubject(contentSubject);
			// 빈 칸은 null 로 둔다. 빈 문자열이 들어가면 @enText.pick 이 한글로 안 떨어진다
			saved.setContentSubjectEn(
					(contentSubjectEn == null || contentSubjectEn.isBlank()) ? null : contentSubjectEn.trim());

			if (dateString != null && !dateString.isBlank()) {
				SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd");
				saved.setDate(format.parse(dateString));
				saved.setHistoryDate(dateString);
			}
			historyContentRepository.save(saved);
		}

		List<HistorySubject> subject = historySubjectRepository.findAllByOrderByStartDesc();
		for(HistorySubject s : subject) {
			s.setContents(historyContentRepository.findAllBySubjectIdOrderByDateDesc(s.getId()));
		}
		model.addAttribute("list",subject);

		return "admin/historyManager :: #history-subject-wrap";
	}

	@RequestMapping(value = "/historyDelete",
		    method = RequestMethod.POST
	)
	public String historyDelete(
			Long id,
			int code,
			Model model
			) {
		
		if(code == 1) {
			historySubjectRepository.deleteById(id);
		}else if(code == 0){
			historyContentRepository.deleteById(id);
		}
		
		List<HistorySubject> subject = historySubjectRepository.findAllByOrderByStartDesc();
		for(HistorySubject s : subject) {
			s.setContents(historyContentRepository.findAllBySubjectIdOrderByDateDesc(s.getId()));
		}
		model.addAttribute("list",subject);
		
		return "admin/historyManager :: #history-subject-wrap";
	}
	
	
	
	
	//******************************공지사항관리
	
	/**
	 * 분류를 새로 만든다. 목록 맨 뒤에 붙는다. 순서는 끌어서 바꾼다.
	 * 인증서 분류(certificationSortInsert) 와 같은 방식이다
	 */
	@PostMapping("/noticeSubjectInsert")
	@ResponseBody
	public String noticeSubjectInsert(
			@RequestParam("text") String text,
			@RequestParam(value="textEn", required=false) String textEn
			) {

		String ko = text == null ? "" : text.trim();
		if (ko.isEmpty()) {
			return "EMPTY";
		}
		if (noticeSubjectRepository.existsByText(ko)) {
			return "DUP";
		}

		NoticeSubject subject = new NoticeSubject();
		subject.setText(ko);
		subject.setTextEn(textEn == null || textEn.isBlank() ? null : textEn.trim());
		subject.setSortIndex(nextNoticeSubjectIndex());
		noticeSubjectRepository.save(subject);
		return "ok";
	}

	/** 이름을 고친다. 공지는 id 로 물려 있어 이름을 바꿔도 따라온다 */
	@PostMapping("/noticeSubjectUpdate")
	@ResponseBody
	public String noticeSubjectUpdate(
			@RequestParam("id") Long id,
			@RequestParam("text") String text,
			@RequestParam(value="textEn", required=false) String textEn
			) {

		NoticeSubject subject = noticeSubjectRepository.findById(id).orElse(null);
		if (subject == null) {
			return "NONE";
		}

		String ko = text == null ? "" : text.trim();
		if (ko.isEmpty()) {
			return "EMPTY";
		}
		if (!ko.equals(subject.getText()) && noticeSubjectRepository.existsByText(ko)) {
			return "DUP";
		}

		subject.setText(ko);
		subject.setTextEn(textEn == null || textEn.isBlank() ? null : textEn.trim());
		noticeSubjectRepository.save(subject);
		return "ok";
	}

	/**
	 * 분류를 지운다. 그 분류를 쓰는 공지가 있으면 막는다.
	 * 예전에는 그냥 지워서 공지가 분류를 잃었다.
	 * 화면 JS 에는 막는 안내문구가 있었으나 서버가 그 응답을 보낸 적은 없다
	 */
	@PostMapping("/noticeSubjectDelete")
	@ResponseBody
	public String noticeSubjectDelete(@RequestParam("id") Long id) {

		long used = noticeRepository.countByNoticeSubject_Id(id);
		if (used > 0) {
			return "USED:" + used;
		}
		noticeSubjectRepository.deleteById(id);
		return "ok";
	}

	/** 끌어 놓은 순서를 저장한다 */
	@PostMapping("/noticeSubjectOrder")
	@ResponseBody
	public String noticeSubjectOrder(@RequestParam("ids") List<Long> ids) {
		int index = 1;
		for (Long id : ids) {
			NoticeSubject subject = noticeSubjectRepository.findById(id).orElse(null);
			if (subject != null) {
				subject.setSortIndex(index++);
				noticeSubjectRepository.save(subject);
			}
		}
		return "ok";
	}

	/** 목록 맨 뒤 번호. 한 건도 없으면 1 이다 */
	private int nextNoticeSubjectIndex() {
		return noticeSubjectRepository.findAll().stream()
				.map(NoticeSubject::getSortIndex)
				.filter(i -> i != null)
				.mapToInt(Integer::intValue)
				.max().orElse(0) + 1;
	}

	@GetMapping("/noticeSubjectManager")
	public String noticeSubjectManager(
			Model model
			) {

		List<NoticeSubject> subjects = noticeSubjectRepository.findAllByOrderBySortIndexAscIdAsc();

		// 분류마다 속한 공지가 몇 건인지 같이 보낸다.
		// 삭제가 막히는 이유를 누르기 전에 알 수 있어야 한다
		Map<Long, Long> useCounts = new LinkedHashMap<>();
		for (NoticeSubject s : subjects) {
			useCounts.put(s.getId(), noticeRepository.countByNoticeSubject_Id(s.getId()));
		}

		model.addAttribute("subject", subjects);
		model.addAttribute("useCounts", useCounts);
		return "admin/noticeSubjectManager";
	}
	
	@GetMapping("/noticeManager")
	public String noticeManager(
			Model model,
			@PageableDefault(size = 10) Pageable pageable
			) {
		
		Page<Notice> notices = noticeRepository.findAllByOrderByDateDesc(pageable);
		
		int startPage = Math.max(1, notices.getPageable().getPageNumber() - 4);
		int endPage = Math.min(notices.getTotalPages(), notices.getPageable().getPageNumber() + 4);
		model.addAttribute("notices", notices);
		model.addAttribute("startPage", startPage);
		model.addAttribute("endPage", endPage);
		
		return "admin/noticeManager";
	}
	
	@PostMapping("/noticeUpdate")
	public String noticeUpdate(
			Notice notice,
			Model model
			)throws IOException {
	    String html = notice.getContent();
	    
	    
	    String processed = imageProcessor.processEditorImages(notice.getContent(), "notice");
	    notice.setContent(processed);

	    // 영문 본문도 같은 처리를 한다. 비어 있으면 건드리지 않는다
	    if (notice.getContentEn() != null && !notice.getContentEn().isBlank()) {
	        notice.setContentEn(imageProcessor.processEditorImages(notice.getContentEn(), "notice"));
	    }

	    
	    // 🔹 첫 번째 이미지 경로 추출 & 가공
	    String firstImg = extractFirstImageUrl(processed);
	    if (firstImg != null) {
	        firstImg = firstImg.replaceAll("https?://[^/]+", ""); // 도메인 제거
	        firstImg = firstImg.replaceAll("(\\?[^\"'>]*)", "");  // ? 파라미터 제거
	    }
	    notice.setImageUrl(firstImg);

	    noticeService.noticeUpdate(notice);

	    model.addAttribute("subject", noticeSubjectRepository.findAllByOrderBySortIndexAscIdAsc());
	    model.addAttribute("notice", noticeRepository.findById(notice.getId()).get());
	    return "admin/noticeDetail";
	}
	
	@RequestMapping(value = "/noticeDetail/{id}",
		    method = {RequestMethod.GET, RequestMethod.POST}
	)
	public String noticeDetail(
			@PathVariable Long id,
			Model model
			) {
		model.addAttribute("subject", noticeSubjectRepository.findAllByOrderBySortIndexAscIdAsc());
		model.addAttribute("notice", noticeRepository.findById(id).get());
		return "admin/noticeDetail";
	}
	
	@GetMapping("/noticeInsertForm")
	public String noticeInsertForm(
			Model model
			) {
		
		model.addAttribute("subject", noticeSubjectRepository.findAllByOrderBySortIndexAscIdAsc());
		return "admin/noticeInsertForm";
	}
	
	
	
	@PostMapping("/noticeInsert")
	public String noticeInsert(
			Notice notice, Model model,
			RedirectAttributes rttr
			)throws IOException  {
		
		
		 String processedContent = imageProcessor.processEditorImages(notice.getContent(), "notice");
		    notice.setContent(processedContent);

		    // 영문 본문도 같은 처리를 한다. 비어 있으면 건드리지 않는다
		    if (notice.getContentEn() != null && !notice.getContentEn().isBlank()) {
		        notice.setContentEn(imageProcessor.processEditorImages(notice.getContentEn(), "notice"));
		    }
		   // 본문에서 첫 번째 이미지 추출
		   String firstImg = extractFirstImageUrl(processedContent);
		    if (firstImg != null && firstImg.length() > 500) {
		        firstImg = firstImg.substring(0, 500);
		    }
		    
	    notice.setImageUrl(firstImg);

	    // 날짜 및 분류 세팅
	    notice.setDate(new Date());
	    notice.setNoticeSubject(
	        noticeSubjectRepository.findById(notice.getSubjectId())
	            .orElseThrow(() -> new IllegalArgumentException("잘못된 분류 ID"))
	    );

	    // 저장
	    noticeRepository.save(notice);

	    // 메시지 전달 후 리다이렉트
	    rttr.addFlashAttribute("msg", "공지사항이 등록되었습니다.");
	    return "redirect:/admin/noticeManager";
		
	}
	
	
	private String extractFirstImageUrl(String html) {
	    var doc = Jsoup.parse(html == null ? "" : html);
	    var img = doc.selectFirst("img[src]");
	    return (img != null) ? img.attr("src") : null;
	}
	
	
	
	@RequestMapping(value = "/noticeDelete/{id}",
		    method = RequestMethod.POST
	)
	@ResponseBody
	public String noticeDelete(
			@PathVariable Long id
			) {
		
		
		Notice notice = noticeRepository.findById(id).orElse(null);
		if(notice != null) {
			deleteNoticeImages(notice);
			noticeRepository.deleteById(id);
		}
		
		String msg = "공지사항이 삭제 되었습니다.";
		return "<script>alert('"+ msg +"'); location.href='/admin/noticeManager'</script>";
		
	}
	
	
	
	private void deleteNoticeImages(Notice notice) {
		Set<String> targets = new HashSet<>();
		
		if(notice.getImageUrl() != null) {
			targets.add(notice.getImageUrl());
		}
		
		Document doc = Jsoup.parse(notice.getContent() == null ? "" : notice.getContent());
		
		for(Element img : doc.select("img[src]")) {
			targets.add(img.attr("src"));
		}
		
		Path base = Paths.get(System.getProperty("user.dir"), "upload", "front", "images")
				.toAbsolutePath().normalize();
		
		for(String src : targets) {
			String rel = toUploadRelativePath(src);
			if(rel == null) continue;
			
			if(!rel.startsWith("notice/editor")) continue;
			
			Path filePath = base.resolve(rel).normalize();
			if(!filePath.startsWith(base)) continue;
			
			try {
				Files.deleteIfExists(filePath);
				deleteEmptyParents(filePath.getParent(), base.resolve("notice"));
			}catch(Exception ignore) {
				
			}
		}
	}
	
	private String toUploadRelativePath(String src) {
		if(src == null) return null;
		
		src = src.replaceAll("https?://[^/]+", "");
		int q = src.indexOf('?');
		
		if(q >= 0) src = src.substring(0, q);
		
		final String prefix = "/upload/";
		if(!src.startsWith(prefix)) return null;
		
		return src.substring(prefix.length());
	}
	
	private void deleteEmptyParents(Path dir, Path stopDir) throws IOException {
		while(dir != null && dir.startsWith(stopDir)) {
			try(var stream = Files.list(dir)) {
				if(stream.findAny().isPresent()) break;
			}
			
			Files.deleteIfExists(dir);
			dir = dir.getParent();
		}
	}
	
	
	//******************************사이트관리
	@GetMapping("/siteManager")
	public String siteManager(
			Model model
			) {
		if(companyInfoRepository.findById(1L).isPresent()) {
			model.addAttribute("company",companyInfoRepository.findById(1L).get());
		}else {
			model.addAttribute("company",new CompanyInfo());
		}
		model.addAttribute("email",companyEmailRepository.findAll());
		model.addAttribute("tldList", allowedEmailTldRepository.findAll());
		model.addAttribute("allowedEmailList", allowedEmailAddressRepository.findAll());
		model.addAttribute("navMenus", navMenuService.all());
		model.addAttribute("pageGroups", pageGroupRepository.findByUseYnOrderByGroupIndexAscPageGroupIdDesc("Y"));
		return "admin/siteManager";
	}

	@PostMapping("/navMenuSave")
	public String navMenuSave(
			@ModelAttribute NavMenuForm form,
			@RequestParam(name = "visibleId", required = false) List<Long> visibleId,
			@RequestParam(name = "newWindowId", required = false) List<Long> newWindowId,
			RedirectAttributes redirect) {
		try {
			navMenuService.saveAll(form.getMenus(), visibleId, newWindowId, AdminId.current());
			redirect.addFlashAttribute("navMenuMessage", "상단 메뉴를 저장했습니다.");
		} catch (RuntimeException e) {
			log.error("상단 메뉴 저장 실패", e);
			redirect.addFlashAttribute("navMenuError", navMenuReason(e));
		}
		return "redirect:/admin/siteManager";
	}

	@PostMapping("/navMenuAdd")
	public String navMenuAdd(
			@RequestParam(name = "nameKo", required = false) String nameKo,
			@RequestParam(name = "nameEn", required = false) String nameEn,
			@RequestParam(name = "url", required = false) String url,
			@RequestParam(name = "newWindow", required = false) String newWindow,
			RedirectAttributes redirect) {
		try {
			navMenuService.add(nameKo, nameEn, url, newWindow != null, AdminId.current());
			redirect.addFlashAttribute("navMenuMessage", "메뉴를 추가했습니다.");
		} catch (RuntimeException e) {
			log.error("상단 메뉴 추가 실패", e);
			redirect.addFlashAttribute("navMenuError", navMenuReason(e));
		}
		return "redirect:/admin/siteManager";
	}

	@PostMapping("/navMenuDelete")
	public String navMenuDelete(
			@RequestParam(name = "deleteId", required = false) Long deleteId,
			RedirectAttributes redirect) {
		try {
			navMenuService.remove(deleteId);
			redirect.addFlashAttribute("navMenuMessage", "메뉴를 삭제했습니다.");
		} catch (RuntimeException e) {
			log.error("상단 메뉴 삭제 실패. deleteId={}", deleteId, e);
			redirect.addFlashAttribute("navMenuError", navMenuReason(e));
		}
		return "redirect:/admin/siteManager";
	}

	private String navMenuReason(RuntimeException e) {
		if (e instanceof IllegalArgumentException && e.getMessage() != null) {
			return e.getMessage();
		}
		return "처리하지 못했습니다. nav_menu 테이블이 있는지 확인해 주세요.";
	}
	
	@RequestMapping(value = "/companyInfoInsert",
		    method = RequestMethod.POST
	)
	public String companyInfoInsert(
			CompanyInfo companyInfo,
			Model model
			) {
		companyInfoService.changeCompanyInfo(companyInfo);

		if(companyInfoRepository.findById(1L).isPresent()) {
			model.addAttribute("company",companyInfoRepository.findById(1L).get());
		}else {
			model.addAttribute("company",new CompanyInfo());
		}
		return "admin/siteManager :: #companyInfoForm";
	}
	

	/**
	 * 회사소개 상단 배너를 올린다. 한글·영문 각각이고 둘 다 선택이다.
	 * 안 고른 쪽은 그대로 둔다.
	 */
	@PostMapping("/aboutBannerUpload")
	public String aboutBannerUpload(
			@RequestParam(required = false) MultipartFile aboutBannerFile,
			@RequestParam(required = false) MultipartFile aboutBannerEnFile,
			Model model
			) {
		companyInfoService.saveAboutBanner(aboutBannerFile, aboutBannerEnFile);
		model.addAttribute("company", companyInfoRepository.findById(1L).orElseGet(CompanyInfo::new));
		return "admin/siteManager :: #aboutBannerForm";
	}

	/** 올린 배너를 치운다. 기본 그림으로 돌아간다 */
	@PostMapping("/aboutBannerClear")
	public String aboutBannerClear(
			@RequestParam(defaultValue = "false") boolean english,
			Model model
			) {
		companyInfoService.clearAboutBanner(english);
		model.addAttribute("company", companyInfoRepository.findById(1L).orElseGet(CompanyInfo::new));
		return "admin/siteManager :: #aboutBannerForm";
	}

	@PostMapping("/siteLogoUpload")
	public String siteLogoUpload(
			@RequestParam(required = false) MultipartFile headerLogoFile,
			@RequestParam(required = false) MultipartFile headerLogoMobileFile,
			@RequestParam(required = false) MultipartFile footerLogoFile,
			Model model
			) {
		companyInfoService.saveSiteLogo(headerLogoFile, headerLogoMobileFile, footerLogoFile);
		model.addAttribute("company", companyInfoRepository.findById(1L).orElseGet(CompanyInfo::new));
		model.addAttribute("siteLogo", companyInfoService.resolveSiteLogo());
		return "admin/siteManager :: #siteLogoForm";
	}

	@PostMapping("/siteLogoClear")
	public String siteLogoClear(
			@RequestParam String slot,
			Model model
			) {
		companyInfoService.clearSiteLogo(slot);
		model.addAttribute("company", companyInfoRepository.findById(1L).orElseGet(CompanyInfo::new));
		model.addAttribute("siteLogo", companyInfoService.resolveSiteLogo());
		return "admin/siteManager :: #siteLogoForm";
	}

	//******************************회사 이메일관리
	@PostMapping("/emailInsert")
	public String emailInsert(@RequestParam("email") String email, Model model) {
	    CompanyEmail companyEmail = new CompanyEmail();
	    companyEmail.setEmail(email);
	    companyEmailRepository.save(companyEmail);

	    model.addAttribute("email", companyEmailRepository.findAll());
	    model.addAttribute("company", companyInfoRepository.findById(1L).get());
	    return "admin/siteManager :: #emailForm";
	}
	
	@RequestMapping(value = "/deleteEmail",
		    method = RequestMethod.POST
	)
	public String deleteEmail(
			@RequestParam(value="email[]") Long[] email,
			Model model
			) {
		
		for(Long id : email) {
			companyEmailRepository.deleteById(id);
		}
		model.addAttribute("email", companyEmailRepository.findAll());
		model.addAttribute("company",companyInfoRepository.findById(1L).get());
		return "admin/siteManager :: #emailForm";
	}

	//******************************허용 TLD 관리
	@PostMapping("/tldInsert")
	@ResponseBody
	public ResponseEntity<String> tldInsert(@RequestParam("tld") String tld) {
		String cleaned = tld.trim().toLowerCase().replaceAll("^\\.*", "");
		if (cleaned.isEmpty()) {
			return ResponseEntity.badRequest().body("TLD를 입력해 주세요.");
		}
		AllowedEmailTld entity = new AllowedEmailTld();
		entity.setTld(cleaned);
		allowedEmailTldRepository.save(entity);
		return ResponseEntity.ok("추가되었습니다.");
	}

	@PostMapping("/deleteTld")
	@ResponseBody
	public ResponseEntity<String> deleteTld(@RequestParam("ids[]") Long[] ids) {
		for (Long id : ids) {
			allowedEmailTldRepository.deleteById(id);
		}
		return ResponseEntity.ok("삭제되었습니다.");
	}

	//******************************허용 이메일 주소 관리
	@PostMapping("/allowedEmailInsert")
	@ResponseBody
	public ResponseEntity<String> allowedEmailInsert(@RequestParam("email") String email) {
		String cleaned = email.trim().toLowerCase();
		if (cleaned.isEmpty()) {
			return ResponseEntity.badRequest().body("이메일을 입력해 주세요.");
		}
		AllowedEmailAddress entity = new AllowedEmailAddress();
		entity.setEmail(cleaned);
		allowedEmailAddressRepository.save(entity);
		return ResponseEntity.ok("추가되었습니다.");
	}

	@PostMapping("/deleteAllowedEmail")
	@ResponseBody
	public ResponseEntity<String> deleteAllowedEmail(@RequestParam("ids[]") Long[] ids) {
		for (Long id : ids) {
			allowedEmailAddressRepository.deleteById(id);
		}
		return ResponseEntity.ok("삭제되었습니다.");
	}

	@RequestMapping(value = "/changeEmailStatus",
		    method = RequestMethod.POST
	)
	public String changeEmailStatus(
			Model model,
			Boolean companyEmailCheck
			) {
		
		companyInfoService.changeCompanyMail(companyEmailCheck);
		if(companyInfoRepository.findById(1L).isPresent()) {
			model.addAttribute("company",companyInfoRepository.findById(1L).get());
		}else {
			model.addAttribute("company",new CompanyInfo());
		}
		
		return "admin/siteManager :: #companyEmailCheck";
	}
	
	

	
	//****************************************이벤트 Page등록
	 	@GetMapping("/pageManager")
	    public String list(@RequestParam(required = false) Long groupId, Model model) {
	        model.addAttribute("groupId", groupId);
	        model.addAttribute("groupList", pageContentAdminService.getGroupList());
	        model.addAttribute("pageList", pageContentAdminService.getList(groupId));
	        return "admin/page/list";
	    }

	  	@GetMapping("/pageManager/form")
	    public String form(@RequestParam(required = false) Long id, Model model) {
	        System.out.println("pageManager form 진입");

	        PageContent page;
	        if (id != null) {
	            page = pageContentAdminService.getDetail(id);
	        } else {
	            page = new PageContent();
	            page.setPageGroup(new PageGroup());
	            page.setUseYn("Y");
	            page.setPageType("PAGE");
	            page.setPageIndex(0);
	        }

	        model.addAttribute("page", page);
	        model.addAttribute("groupList", pageContentAdminService.getGroupList());
	        return "admin/page/write";
	    }
	  	
	  	
	  	@GetMapping("/pageManager/form/{id}")
	  	public String editForm(@PathVariable Long id, Model model) {
	  	    PageContent page = pageContentAdminService.getDetail(id);

	  	    model.addAttribute("page", page);
	  	    model.addAttribute("groupList", pageContentAdminService.getGroupList());
	  	    return "admin/page/write";
	  	}

	  	@PostMapping("/pageManager")
	  	public String save(@ModelAttribute("page") PageContent page,
	  	                   @RequestParam(required = false) MultipartFile visualFile,
	  	                   RedirectAttributes redirectAttributes) {
	  	    try {
	  	        Long savedId = pageContentAdminService.save(page, visualFile);
	  	        redirectAttributes.addFlashAttribute("message", "저장되었습니다.");
	  	        return "redirect:/admin/pageManager/form/" + savedId;
	  	    } catch (Exception e) {
	  	        e.printStackTrace();
	  	        redirectAttributes.addFlashAttribute("message", e.getMessage());

	  	        if (page.getPageContentId() != null) {
	  	            return "redirect:/admin/pageManager/form/" + page.getPageContentId();
	  	        }
	  	        return "redirect:/admin/pageManager/form";
	  	    }
	  	}
	    
	    @PostMapping("/pageGroup/save")
	    @ResponseBody
	    public Map<String, Object> save(@ModelAttribute PageGroup pageGroup) {
	        Long pageGroupId = pageGroupAdminService.save(pageGroup);
	        return Map.of(
	                "result", true,
	                "pageGroupId", pageGroupId
	        );
	    }

	    @PostMapping("/pageManager/delete")
	    public String delete(@RequestParam Long id, RedirectAttributes redirectAttributes) {
	        pageContentAdminService.delete(id);
	        redirectAttributes.addFlashAttribute("message", "사용 안 함으로 바꿨습니다.");
	        return "redirect:/admin/pageManager";
	    }

	    // DB 에서 실제로 지운다. 위의 사용 안 함과 달리 되돌릴 수 없다.
	    // 사용 안 함(N) 인 것만 지워진다.
	    @PostMapping("/pageManager/remove")
	    public String removePage(@RequestParam Long id, RedirectAttributes redirectAttributes) {
	        try {
	            pageContentAdminService.deleteForever(id);
	            redirectAttributes.addFlashAttribute("message", "페이지를 DB 에서 삭제했습니다.");
	        } catch (Exception e) {
	            redirectAttributes.addFlashAttribute("message", e.getMessage());
	        }
	        return "redirect:/admin/pageManager";
	    }

	    // 그룹을 지우면 그 안의 페이지도 같이 사라지고 주소(basePath)도 없어진다.
	    // 그룹 안의 페이지가 전부 사용 안 함(N) 이어야 지워진다.
	    @PostMapping("/pageManager/removeGroup")
	    public String removePageGroup(@RequestParam Long groupId, RedirectAttributes redirectAttributes) {
	        try {
	            int removed = pageContentAdminService.deleteGroupForever(groupId);
	            redirectAttributes.addFlashAttribute("message",
	                    "그룹과 그 안의 페이지 " + removed + "개를 DB 에서 삭제했습니다.");
	        } catch (Exception e) {
	            redirectAttributes.addFlashAttribute("message", e.getMessage());
	        }
	        return "redirect:/admin/pageManager";
	    }

}


