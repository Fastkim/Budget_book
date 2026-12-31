# 차곡 · 나의 일상을 담는 가계부

매일의 지출과 월급·기타 수입을 기록하고, 월별·연별 흐름을 확인하는 한국어 가계부입니다. Supabase에 연결되는 HTML/CSS/JavaScript 앱으로, GitHub Pages의 저장소 하위 경로에서도 사용할 수 있습니다.

## 할 수 있는 일

- 지출·수입 추가, 수정, 삭제
- 날짜, 분류, 금액, 결제 수단, 메모 기록
- 일별 지출, 월별·연별 수입/지출/잔액 통계와 분류별 분석
- 내역 검색 및 필터
- JSON 백업 내보내기·가져오기와 CSV 내보내기
- 데스크톱·모바일 화면 지원

로그인 후 데이터 관리에서 예시 기록을 볼 수 있습니다. 예시 기록은 개인 백업에 포함되지 않습니다.

## 로컬에서 실행

Node.js 20 이상이 필요합니다. 설치할 패키지는 없습니다.

```sh
npm run dev
```

브라우저에서 <http://127.0.0.1:4173>을 여세요. HTML 파일을 직접 여는 대신 개발 서버를 사용하세요. 종료는 `Ctrl+C`입니다.

```sh
npm test
npm run build
npm run preview
```

`npm test`는 날짜·금액 검증, 월별·연별 집계, 백업 가져오기 등을 검사합니다. `npm run build`는 필요한 정적 파일만 `dist/`로 복사하고, `npm run preview`는 빌드 결과를 제공합니다. 기본 포트가 사용 중이면 `PORT` 환경변수로 다른 포트를 지정하세요.

## GitHub Pages에 배포

1. GitHub에서 저장소를 만들고 이 프로젝트를 `main` 또는 `master` 브랜치에 업로드합니다. 무료 개인 계정이라면 공개 저장소를 사용할 수 있습니다.
2. 저장소의 **Settings → Pages → Build and deployment → Source**에서 **GitHub Actions**를 선택합니다.
3. **Actions → Deploy Chagok to GitHub Pages → Run workflow**를 실행합니다. 이후 `main`/`master`에 변경사항을 올리면 테스트와 배포가 자동 실행됩니다.
4. 실행이 성공하면 **Settings → Pages** 또는 배포 작업의 `github-pages` 환경에서 사이트 주소를 확인합니다.

보통 `https://사용자이름.github.io/저장소이름/` 주소로 제공됩니다. 이 프로젝트에 포함된 워크플로는 `dist/`만 배포합니다. 별도의 API 키나 개인 액세스 토큰은 필요하지 않습니다. 기본 브랜치가 `main`/`master`가 아니라면 `.github/workflows/pages.yml`의 `branches`를 수정하세요.

배포 방식과 제공 범위는 [GitHub Pages 공식 문서](https://docs.github.com/en/pages/getting-started-with-github-pages/using-custom-workflows-with-github-pages)를 참고하세요. 이 프로젝트의 저장소는 [Fastkim/Budget_book](https://github.com/Fastkim/Budget_book)이며, 배포 실행 결과는 저장소의 Actions에서 확인할 수 있습니다.

## 로그인과 기록 보관

홈과 모든 하위 메뉴에서 Google 로그인이 필요합니다. 등록된 소유자의 가계부를 불러온 후 요청한 메뉴가 열립니다. 기본 화면은 대시보드입니다. 로그인 토큰은 메모리에만 보관하므로 새로고침하거나 새 창으로 열면 다시 로그인합니다. 로그아웃은 데이터 관리에서 할 수 있습니다.

가계부는 Supabase에 저장됩니다. 다른 기기의 변경은 데이터 관리에서 **새로 불러오기**로 확인하세요. 이전 버전이 브라우저에 저장했던 자료는 읽거나 지우지 않습니다. JSON 백업을 가져오면 같은 ID의 내역은 백업 내용으로 교체되므로 중복 가져오기에 유의하세요.

## Google 로그인 설정

GitHub Pages는 정적 파일을 공개 배포합니다. 실제 기록 접근은 Supabase의 소유자별 RLS가 제한합니다. 로컬 미리보기의 로그인도 배포 주소로 돌아오므로 로컬 테스트에는 모의 인증을 사용하세요.

운영자는 Supabase Auth의 Google 공급자에 웹 OAuth 클라이언트 ID와 비밀 값을 등록하고 Google에 Supabase 콜백 URL을 등록하세요. Supabase의 허용 리디렉션은 https://fastkim.github.io/Budget_book/ 입니다. Google 로그인 후 대시보드에서 본인의 인증된 사용자 UUID를 확인해 SQL Editor에서 아래 쿼리로 한 번만 등록하세요. 등록 전에는 기록을 읽거나 쓸 수 없습니다.

```sql
insert into public.chagok_books(owner_id)
select id from auth.users where id = '<본인 UUID>'::uuid and email_confirmed_at is not null
on conflict do nothing;
```

 백업 파일에도 소비·수입 기록이 들어 있으므로 개인 파일로 보관하세요.

## 구성

```text
index.html                 페이지 진입점
src/                       화면, 스타일, 가계부 계산
scripts/serve.mjs          로컬 정적 서버
scripts/build.mjs          GitHub Pages용 정적 빌드
tests/                     계산·검증 테스트
.github/workflows/pages.yml 자동 테스트·배포
```
