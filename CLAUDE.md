# CLAUDE.md — pilsa-backend

필사(pilsagraphy) 동아리 홈페이지 백엔드. Spring Boot 3.4 (Java 17) + MyBatis + MySQL 8 + Redis + JWT.

## 절대 금지

### `dev` · `main` · `release` 에 직접 push 하지 않는다
- 어떤 경우에도 이 세 브랜치로 직접 push 하지 않는다. 작업은 항상 별도 브랜치에서 하고 PR 로 올린다.
- 사용자가 명시적으로 지시하지 않는 한 **push 자체를 하지 않는다.** 커밋도 지시가 있을 때만 한다.
- 이 세 브랜치를 체크아웃해 작업하지 않는다. 최신화가 필요하면 작업 브랜치에서 `git merge origin/dev` 로 받아온다.
- force push (`--force`, `--force-with-lease`)는 어느 브랜치에서도 하지 않는다.

### `.gitignore` 를 건드리지 않는다
- 항목을 추가·삭제·수정하지 않는다. 무엇을 추적할지는 사용자가 정하는 영역이다.
- `application.properties` 등 무시되는 설정 파일은 **그렇게 되어 있는 것이 의도**다.
  커밋에 실리지 않는다는 이유로 코드에 기본값을 심거나 우회 경로를 만들지 않는다.
- 무시된 파일 때문에 문제가 보이면 고치지 말고 사용자에게 보고한다.

## 빌드/실행
```bash
./gradlew compileJava          # 컴파일 검증
./gradlew build -x test        # 빌드
./gradlew bootRun              # 실행 (기본 8080)
```
- DB: `application.properties`의 qa_pilsa (원격 MySQL). Flyway/Liquibase **없음** — DDL은 DB에 수동 적용하며,
  **.sql 파일을 레포에 커밋하지 않는 것이 팀 컨벤션**.
- Redis: 이메일 인증번호·아이디찾기 인증 상태. (리프레시 토큰은 무상태 JWT 쿠키 — Redis 미사용). Swagger: `/swagger-ui/index.html`.

## 패키지 구조 — **UI 페이지 단위 또는 DB 테이블 단위**로 맞춘다
```
com.back
├── auth            # 로그인/회원가입/토큰 + 신분·권한 조회(GET /api/role) + 이메일 인증번호(/api/mail/**)
├── board           # 게시판 (posts/comments/boards). 게시판은 데이터로 정의됨
│   └── report      # 신고 접수 (POST /api/user/reports) — 게시글/댓글에 대한 회원 기능이라 board 하위
├── mypage          # 마이페이지 — notification(발행 훅 + 알림 수신 기기 등록부=웹 푸시).
│                   #   알림 발행·알림함 API 는 담당자 과제로 비워둠
├── event           # 일정 조회(회원 달력, 공개) + 구글 캘린더 구독 피드(/api/event/calendar.ics)
├── donation        # 명예의전당 (donations)
├── org             # 조직 공개 조회 — 역대 회장(org_presidents)·학기별 임원진(org_members) + 회장 사진. 편집은 admin.org
├── guestbook       # 방명록 (guestbook_notes/stickers) — 비로그인 작성 허용(permitAll), Redis cooldown 도배 방지. 관리는 admin.guestbook
├── stats           # 통계 — 접속 기록(JWT 필터 훅) + 급상승 집계·주간 가입·보존기간 정리 배치.
│                   #   수집·집계만 있고 조회 API 는 아직 없다
├── admin           # 관리자 화면 전용 도메인
│   ├── common      # AdminServiceSupport (페이지 보정·LIKE 이스케이프 등 관리자 화면 공용 헬퍼)
│   ├── event       # 일정 등록/수정/삭제 (AdminEventMapper — 관리 쿼리는 자기 패키지 소유)
│   ├── board       # 게시판 관리 (생성/수정/권한 설정)
│   ├── post        # 게시글 관리 (조회 전용 — 조치는 신고 관리 select-*)
│   ├── comment     # 댓글 관리 (조회 전용 — 조치는 신고 관리 select-*, targetType=comment)
│   ├── moderation  # 게시글·댓글 공통 조치(blind/restore/softDelete) + moderation_log/penalty_log
│   ├── org         # 조직도 편집 (기수·사진·학기 명단 통째 교체) — 운영 관리
│   ├── guestbook   # 방명록 관리 (글 숨김/복원, 스티커) — 운영 관리
│   ├── quote       # 이 주의 문장 — 공개 랜덤(/api/quotes/current)도 예외적으로 여기 소속(PM 허용)
│   ├── reminder    # 관리 레벨 3 할 일 알림 배치(ADMIN_TASK) — 학기 말 졸업생 신분 변경 · 학기 초 재등록 · 이 주의 문장 소진
│   ├── sanction    # 제재 현황/해제 + 주의→경고→정지 에스컬레이션 + 신고 처리(ReportAdminService, select-*)
│   │                 BulkResultResponse(부분 성공 응답)도 여기 소속
│   └── user        # 회원 관리 (users)
└── global          # 인프라 계층만: config, security(JWT·AuthUtils), util(FileStorageUtil), exception
```
매퍼 XML: `src/main/resources/mapper/<도메인 경로>/*.xml`.

## 핵심 도메인 규칙

### 권한은 URL이 아니라 **데이터**로 판정한다
- 사용자 2축: `users.member_type`(STUDENT/ALUMNI) + `users.admin_level`(0=일반, 1~3=관리자).
  JWT 필터가 매 요청 DB 최신값으로 `ROLE_STUDENT|ROLE_ALUMNI`, `ROLE_ADMIN`, `ADMIN_LV_{n}` 부여.
- **URL에 신분(stu/alu) 접두사를 쓰지 않는다.** 회원 API는 `/api/user/**` 하나로 묶는다 —
  게시판은 `/api/user/boards/{boardId}/**`, 내 정보는 `/api/user/mypage/**`, 신고는 `/api/user/reports`.
  공개 리소스는 `/api/donations`·`/api/quotes/current`·`/api/event`. 관리자는 `/api/admin/**`.
  경로 정본은 `api_endpoints` 테이블이며, 코드가 그 표기를 따른다.
- SecurityConfig는 `/api/admin/**`=ADMIN, 그 외 회원 API는 **로그인 여부만** 확인.
  신분별 접근은 각 도메인이 `AuthUtils`(global.security)로 판정한다. 신분을 URL 접두사로 가르지 않는다 —
  관리자가 런타임에 만든 게시판의 열람 대상을 정적 URL로 표현할 수 없기 때문.
- 게시판: `boards.read_scope`(MEMBER=재학+졸업 / STUDENT=재학 / ALUMNI=졸업) + `boards.write_level`(0~3).
  **전체 공개(ALL)는 없다** — 게시판은 최소 로그인 회원이어야 열람 가능하며, 비로그인 공개는 게시판이 아닌 공개 리소스만.
  판정 로직은 `BoardPolicy.canRead/canWrite`, 진입점은 `BoardPolicyService.requireReadable/requireWritable`.
- **인증 코드 중복 금지**: 현재 사용자 id·관리자 여부·관리레벨은 전부 `AuthUtils`를 쓴다.

### 재학생 / 동문회 나눔 (PM 2026-11-29)
- 일정 `events.audience`: STUDENT(재학생, 공개) · ALUMNI(동문회 전용 — 로그인한 동문회 회원·관리자만, 공개 ICS 피드 제외) · MEMBER(전체, 공개).
  등록·수정·삭제는 재학생 관리자=STUDENT, 동문회 관리자=ALUMNI·MEMBER, **레벨 3 은 전부** (`EventAudience`).
- 알림 대상 `NotifyTarget`(STUDENT/ALUMNI/MEMBER): 볼 수 없는 쪽엔 못 보내고, 레벨 1·2 는 자기 신분에게만, 레벨 3 만 양쪽.
  수신은 레벨 1·2 관리자도 **자기 신분 쪽만**, 레벨 3 은 양쪽 (`findUserIdsByTarget`, PM 2026-11-30).
- 공지게시판은 재학생/동문회 두 개(`read_scope` STUDENT/ALUMNI) — 신분 전용 게시판 글쓰기는 그 신분만(레벨 3 예외, `BoardPolicy.canWrite`).
  `boards.member_name` 은 회원에게 보이는 이름(관리자는 `name`), 비로그인 목록은 같은 이름을 하나로 묶고 403 에 `redirectBoardId` 를 준다.
- 연동 캘린더(구글·네이버·카카오·아이폰 전용 구독 `ics`)는 `sync_student`/`sync_alumni` 두 스위치 (`CalendarLinkScope`, `PUT .../calendar/{provider}/scopes`).
  아이폰 전용 구독은 `user_calendar_feed` token 주소(`/api/event/feed/{token}.ics`) — 공개 피드엔 동문회 전용이 못 들어가서.
- 관리자가 회원 구분을 바꾸면(`UserServiceImpl.updateUser`) 커밋 뒤 `MemberTypeCalendarSync` 가 연동 스위치를 맞추고
  (재학생→동문회는 '둘 다', 반대는 재학생만 + 못 보는 일정 제거) 본인에게 `MEMBER_TYPE` 알림 — 프론트가 다음 접속에 창으로 한 번 띄운다.

### 게시판은 하드코딩하지 않는다
- `BoardType` enum은 **제거됨**. 게시판별 정책(열람·작성 권한, 익명/비밀댓글/첨부/카테고리 사용, 기본 카테고리,
  노출 순서)은 전부 `boards` 테이블 컬럼이며 `BoardPolicy`로 읽는다.
- **글별 공개 범위**(`posts.read_scope`: MEMBER=전체 / STUDENT=재학생 전용 / ALUMNI=동문회 전용)는
  `boards.allow_post_scope=1` **이고** 게시판이 `read_scope='MEMBER'` 일 때만 쓴다(`BoardPolicy.isPostScopeAllowed`).
  볼 수 있는 글 = 관리자 / MEMBER 글 / 내 신분과 같은 범위 / 내가 쓴 글. 규칙은 `PostViewer.canSee`(자바)와
  `BoardMapper.xml` 의 `postVisibleTo`(SQL) 두 곳이 정본이며 **항상 같이 고친다**. 게시글을 읽는 쿼리를 새로 만들면
  `postVisibleTo` 를 반드시 include 한다. 못 보는 글은 403 이 아니라 404(존재 비노출).
  일반 회원은 MEMBER 또는 자기 신분만 고를 수 있고, 목록 필터는 `GET .../posts?readScope=`.
- 관리자가 `/api/admin/boards`로 게시판을 만들면 코드 수정·재배포 없이 `/api/user/boards/{boardId}/**`가 즉시 동작한다.
- 프론트는 게시판 메뉴를 하드코딩할 수 없다 — `GET /api/user/boards`(열람 가능 게시판 목록, canWrite 포함)로 그린다.
- `boards.name`은 화면에 그대로 노출하는 **한글명**(공지사항/자유게시판/정보게시판).
  게시판명을 담는 응답 필드는 어디서든 `boardName`으로 통일 (게시판 목록·관리자 게시글·신고·제재 응답 모두).
- `is_pinned`(상단 고정)는 게시판 종류와 무관하게 **관리자(admin_level≥1)만** 설정 가능.

### 소프트삭제가 대전제 — 물리 삭제는 없다
- posts/comments/events/quotes/boards/notifications 모두 `state`(normal/blind/deleted) 또는 그에 준하는 컬럼 사용.
- 유일한 예외는 `post_likes`(좋아요 토글의 본질이 행 삭제)와 세션성 데이터.
- 학생 화면은 `state='normal'`만. 블라인드·삭제된 콘텐츠는 작성자도 수정 불가(증적 보호).
- 관리자 조치는 반드시 `ModerationService` 경유(로그+벌점 일관성).

### 신고와 제재
- **신고는 관리자든 일반 회원이든 동일하게 `POST /api/user/reports`로 접수**한다.
  관리자가 특별한 점은 신고 없이 곧바로 조치할 수 있다는 것뿐이며, 그 조치는 `admin.moderation`이 담당한다.
- 신고 처리(반려/삭제)는 **대상 단위**로 pending 전부 일괄 종료 — 동일 대상 중복 신고로 벌점이 이중 부과되지 않게 하는 장치이므로 유지할 것.
- 제재: 관리자 삭제 → penalty +2(`caution_per_delete`) → 유효합 10점당 경고 1회(`cautions_per_warning`)
  → 경고 횟수별 `ban_policy`(1주/1달/영구, **3단계 확정**). 수치는 policy_settings에서 로드.
- `ban_log.source`: `auto`(경고 누적) / `manual`(관리자 직접, warning_no=NULL). 수동 조치가 경고로 집계되지 않게 구분.
- users.ban_status/banned_until은 캐시 — 판정은 항상 banned_until 실시간 비교, 스케줄러(일 1회 04시)는 캐시 정리만.
- **회원 탈퇴**(PATCH /api/user/mypage/withdraw): 제재 여부 무관 항상 허용. 개인정보(이름/이메일/아이디/전화/비밀번호) 즉시 파기,
  이름은 '탈퇴한 회원'(글·댓글 작성자 표기가 users 조인이라 즉시 반영), **학번만 복원 불가 해시로 보관** — 재가입 시 signup 이 대조해
  영구차단자는 영구 거부, 정지자는 종료일까지 거부. ban_status/banned_until 은 그 판정 근거이므로 탈퇴 시 리셋 금지.
  관리자 화면(제재 목록/상세)은 탈퇴자 미노출 — 단 **강제 탈퇴**는 admin_withdraw_log(가린 이름·아이디, 사유 필수, 1년 보관)로 '강퇴' 태그(tag=withdrawn)로 나온다 (PM 2026-10-17). 글/댓글은 유지(커뮤니티 맥락 보존).
  일반 탈퇴자 재가입은 **30일 쿨다운**(policy_settings.rejoin_cooldown_days — 계정 양산 어뷰징 차단).
  관리자 강제 탈퇴(PATCH /api/admin/users/{userId}/withdraw)도 동일 처리 — 가입 승인제 대신 사후 정리 방식.
  **강제 탈퇴만 admin_level 3 전용**(되돌릴 수 없는 유일한 조치라서). 블라인드·삭제·제재는 소프트삭제+로그라 Lv1부터 가능.
  회원가입·비밀번호 초기화는 **서버가 이메일 인증 통과 플래그(policy_settings.mail_verified_ttl_minutes, 기본 30분, 1회용)를 직접 검증**한다 — 프론트 검증만으로는 API 직접 호출을 못 막는다.
  활동·제재 이력이 전혀 없는 탈퇴 행은 **90일 후 새벽 배치(04:30)가 물리 삭제**(policy_settings.withdrawn_purge_days) —
  글 있는 탈퇴자 행은 작성자 표기('탈퇴한 회원') 조인 때문에, 제재 이력 행은 재가입 차단 근거라서 남긴다.

### 통계는 원본 하나에서 파생시킨다 (수집·집계만, 조회 API 는 아직 없음)
- 접속 원본은 `stats_access_hourly`(user_id + 시간버킷) **하나**뿐이다. 일·주·월·학기·연 통계는 전부 이 테이블
  GROUP BY 로 만든다 — 단위별 집계 테이블·배치는 데이터가 수억 행일 때 얘기다. 기록 지점은
  `JwtAuthenticationFilter` 인증 성공 직후(`AccessStatsRecorder`, INSERT IGNORE 로 시간대당 1행). 로그아웃은 기록하지 않는다.
- 급상승은 `stats_post_hourly` 한 테이블에서 끝난다: 누적값을 집계 행에 저장해 다음 구간의 기준선으로 쓰고,
  접속자 수는 저장하지 않고 필요할 때 원본에서 센다 → 스냅샷·구간 테이블이 필요 없다.
- **가입 통계만 스냅샷**(`stats_signup_weekly`)이다. 탈퇴 행 정리 배치가 users 를 물리 삭제해 과거 수치가
  소급 감소하고 member_type 도 졸업 시 바뀌므로, 지금 고정하지 않으면 되돌릴 수 없다.
- 배치는 **재실행 안전**해야 한다: 기준선은 구간 시작 **이전** 행만 보고, 후보 조건은 wall clock 이 아니라
  구간 종료 시각으로 판정하고, 적재는 PK upsert, 동점 순위는 post_id 로 확정한다.
- **적재 컷**(`trending_min_delta_score`) 미달 구간은 행을 만들지 않는다. 누적값을 행에 저장하므로 건너뛴
  증가분은 다음 행에서 전부 잡힌다(손실 없음). baseline 은 행 평균(AVG) 금지 — 직전 N구간 `SUM/N` 이다
  (조용한 구간엔 행이 없어 AVG 는 평소 수준을 과대평가한다).
- 급상승 판정은 3관문 전부 통과: `raw_score >= trending_min_score` / `spike_ratio >= trending_spike_ratio`
  (NULL=이력 없음이면 면제) / `rank_no <= trending_top_n`. 댓글은 `state='normal' AND is_private=0` 만 센다.
- 수치는 전부 `policy_settings`(`StatsPolicy`)에서 읽고, 코드에는 행이 없을 때의 기본값만 둔다. 집계 주기도
  정책이라 `@Scheduled` 상수가 아니라 `TrendingScheduleConfig` 의 트리거가 매 실행마다 다시 읽는다.
- 급상승 집계 자체는 알림을 보내지 않는다. **주간 인기 글 알림**(`TrendingNotifyBatch`, 매주 화요일 10시)만 지난 7일 급상승 글을
  `trending_notify_inactive_days` 이상 미접속 회원에게 모아 보낸다 (PM 2026-10-10 결정, `notify_trending` 스위치).
- 통계 조회 API 를 만들 때는 **권한 필터가 필수**다: `admin_level >= 1` 이거나 `read_scope='MEMBER'` 또는
  `read_scope = member_type`. 그래서 집계 행에 `read_scope` 스냅샷을 남겨 뒀다(boards 재조인 없이 필터 가능).
- 배치 순번: 04:00 제재 캐시 → 04:30 탈퇴 행 → 04:40 알림 → **04:50 주간 가입** → **05:00 통계 정리**.
  급상승만 시간 주기(기본 60분)다.

## 주의사항
- `users.role`/`status` 컬럼은 **DB에서 제거됨** — 참조 시 런타임 SQL 오류.
- **`boolean isXxx` 필드 금지, `Boolean isXxx` 사용**: primitive면 자바 빈 프로퍼티명이 `xxx`가 되어
  폼 키 `isPinned`가 바인딩되지 않고 응답 JSON도 `pinned`으로 나간다(실제 발생했던 버그).
- 에러 응답은 항상 JSON 객체 `{"message": ...}`. 정지/차단은 `banType`,`bannedUntil` 필드가 추가된다.
- 미인증=401, 권한부족=403 (SecurityConfig의 exceptionHandling).
- MyBatis 파라미터 2개 이상이면 @Param 필수. 날짜는 문자열 'YYYY-MM-DD'로 받는 API 다수.
- 패키지/클래스 일괄 리네임 시 PowerShell `-replace`는 대소문자 무시라 URL·컬럼명까지 깨뜨린다. `-creplace` 사용 후 경로·필드·SQL 잔존 검사 필수.
