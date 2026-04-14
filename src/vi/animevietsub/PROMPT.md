# AnimeVietSub Extension — Site Analysis Prompt

Tài liệu mô tả cấu trúc HTML **xác thực** từ 3 file HTML thực tế của `animevietsub.id`:
- `.docs/AnimeVietsub/index.html` — trang chủ / danh sách
- `.docs/AnimeVietsub/detail.html` — trang chi tiết phim
- `.docs/AnimeVietsub/playvideo.html` — trang xem phim (chứa player + danh sách tập)

---

## Thông tin cơ bản

| Thuộc tính | Giá trị |
|------------|---------|
| Domain | `https://animevietsub.id` |
| Ngôn ngữ | `vi` |
| Bảo vệ | Cloudflare → dùng `network.cloudflareClient` |
| Theme | Custom (KHÔNG phải Halim/WordPress) |
| AJAX URL | `https://animevietsub.id/ajax/all` |
| Search | `POST /tim-kiem/` — body: `keyword={query}` (form method=post) |

---

## URL Patterns

```
Trang chủ      : /
Popular        : /anime-bo/page/{n}/
Latest         : /anime-moi/                    (trang 1)
                 /anime-moi/trang-{n}.html       (trang 2+)
Search         : POST /tim-kiem/  body: keyword={q}
Detail page    : /phim/{slug}-a{filmId}/
Watch redirect : /phim/{slug}-a{filmId}/xem-phim.html   (redirect → tập mới nhất)
Play page      : /phim/{slug}-a{filmId}/tap-{n}-{episodeId}.html
Theo thể loại  : /the-loai/{genre-slug}/
Theo mùa       : /season/{winter|spring|summer|autumn}/{year}/
```

---

## HTML: Anime Card (list pages — /anime-bo/, /anime-moi/, search results, related)

**Selector: `div.TPostMv div.TPost.B > a`**
(element là `<a>`, không phải wrapper)

```html
<div class="TPostMv">
  <div class="TPost B">
    <a href="/phim/yomi-no-tsugai-a5920/">
      <div class="Image">
        <figure class="Objf TpMvPlay AAIco-play_arrow">
          <img src="https://cdn.animevietsub.id/data/poster/animevsub-KXea6PxlWI.jpg" />
        </figure>
        <span class="mli-eps">TẬP<i>02</i></span>
        <!-- hoặc: <span class="mli-quality">HOÀN<i>TẤT</i></span> cho completed -->
        <!-- hoặc: <span class="mli-quality">FHD</span> cho movie -->
        <div class="anime-extras">
          <div class="anime-avg-user-rating"><i class="fa fa-star"></i>9.5</div>
        </div>
      </div>
      <div class="Title">Song Mệnh Cõi Hoàng Tuyền</div>
    </a>
  </div>
</div>
```

**Lấy data (element là `<a>`):**
```kotlin
anime.setUrlWithoutDomain(element.attr("href"))
anime.title = element.selectFirst("div.Title")?.text() ?: element.attr("title")
anime.thumbnail_url = element.selectFirst("img")?.attr("abs:src")
```

---

## HTML: Detail Page (`/phim/{slug}/`)

### Xác nhận từ `detail.html`: KHÔNG có `#list-server` trên trang này

### Header article

```html
<article class="TPost Single">
  <header>
    <h1 class="Title">Song Mệnh Cõi Hoàng Tuyền</h1>
    <h2 class="SubTitle">Yomi no Tsugai, Daemons of the Shadow Realm, Tsugai of the Underworld</h2>
    <div class="Image">
      <figure class="Objf">
        <img src="https://cdn.animevietsub.id/data/poster/animevsub-KXea6PxlWI.jpg" />
      </figure>
      <!-- Link đến play page: -->
      <a class="watch_button_more" href="https://animevietsub.id/phim/yomi-no-tsugai-a5920/xem-phim.html">Xem phim</a>
    </div>
    <div class="Description">Câu chuyện xoay quanh Yuru...</div>
  </header>
  <footer class="ClFx">
    <p class="Info">
      <span class="Time AAIco-access_time">02/24</span>
      <span class="Date AAIco-date_range"><a href="/danh-sach/all/all/all/2026">2026</a></span>
      <span class="View AAIco-remove_red_eye">183,571 Lượt Xem</span>
    </p>
  </footer>
</article>
```

### Info tabs

```html
<div class="MovieInfo TPost Single">
  <div class="MovieTabNav">
    <div class="Lnk on" data-Mvtab="MvTb-Info">Thông tin phim</div>
    ...
  </div>
  <div class="MvTbCn on anmt" id="MvTb-Info">
    <div class="mvici-left">
      <ul class="InfoList">
        <li class="AAIco-adjust latest_eps">
          <strong>Tập mới:</strong>
          <a href=".../tap-02-112835.html">02</a>
          <a href=".../tap-01-112710.html">01</a>
        </li>
        <li class="AAIco-adjust">
          <strong>Lịch chiếu:</strong> Thứ Bảy vào lúc 23 giờ 30 phút hàng tuần
        </li>
        <li class="AAIco-adjust">
          <strong>Trạng thái:</strong> Phim đang chiếu/Cập Nhật Tập 02 VietSub
        </li>
        <li class="AAIco-adjust">
          <strong>Thể loại:</strong>
          <a href="/anime-bo/">Anime bộ</a>,
          <a href="/the-loai/shounen/">Shounen</a>,
          <a href="/the-loai/phep-thuat/">Fantasy</a>,
          <a href="/the-loai/phieu-luu/">Adventure</a>,
          <a href="/the-loai/hanh-dong/">Action</a>
        </li>
        <li class="AAIco-adjust">
          <strong>Đạo diễn:</strong> Andou Masahiro
        </li>
        <li class="AAIco-adjust">
          <strong>Quốc gia:</strong><a href="/quoc-gia/jp/">Nhật Bản</a>
        </li>
      </ul>
    </div>
    <div class="mvici-right">
      <ul class="InfoList">
        <li class="AAIco-adjust"><strong>Thời lượng:</strong> 02/24</li>
        <li class="AAIco-adjust"><strong>Chất lượng:</strong><span class="Qlty">FHD</span></li>
        <li class="AAIco-adjust"><strong>Rating:</strong><span class="imdb">PG-13 - Teens 13 tuổi trở lên</span></li>
        <li class="AAIco-adjust"><strong>Ngôn ngữ:</strong> VietSub</li>
        <li class="AAIco-adjust"><strong>Studio:</strong><a href="/studio/Bones+Film.html">Bones Film</a></li>
        <li class="AAIco-adjust"><strong>Season:</strong><a href="/season/spring/2026/">Mùa Xuân - 2026</a></li>
      </ul>
    </div>
  </div>
</div>
```

**Selectors Kotlin (dùng Jsoup `:contains()` match text kể cả trong `<strong>`):**
```kotlin
// Thể loại (từ mvici-left)
document.select("ul.InfoList li.AAIco-adjust:contains(Thể loại) a").joinToString(", ") { it.text() }

// Trạng thái
document.select("ul.InfoList li.AAIco-adjust:contains(Trạng thái)").text()
// → "Trạng thái: Phim đang chiếu/Cập Nhật Tập 02 VietSub"

// Đạo diễn
document.select("ul.InfoList li.AAIco-adjust:contains(Đạo diễn)").text()
    .substringAfter("Đạo diễn:").trim()
// → "Andou Masahiro"

// Studio
document.select("ul.InfoList li.AAIco-adjust:contains(Studio) a").text()
// → "Bones Film"

// Season
document.select("ul.InfoList li.AAIco-adjust:contains(Season) a").text()
// → "Mùa Xuân - 2026"
```

### JS variables trên detail page

```javascript
filmInfo.filmID = parseInt('5920');
filmInfo.title  = "Song Mệnh Cõi Hoàng Tuyền";
filmInfo.fullUrl = "https://animevietsub.id/phim/yomi-no-tsugai-a5920/";
```

---

## Episode List — QUAN TRỌNG

> **Detail page KHÔNG có `#list-server`.**
> Danh sách tập đầy đủ chỉ có trên **play page**.

### Chiến lược lấy episode list

```
1. Load detail page → không có #list-server
2. Lấy URL tập mới nhất: li.AAIco-adjust.latest_eps a (first link)
   VD: https://animevietsub.id/phim/yomi-no-tsugai-a5920/tap-02-112835.html
3. Load play page đó → lấy danh sách từ #list-server .list-episode li a.episode-link
```

Fallback nếu `latest_eps` không có:
```kotlin
doc.selectFirst("a.watch_button_more, a[href*='xem-phim.html']")?.attr("abs:href")
```

### HTML episode list (trên play page)

**Selector: `#list-server .list-episode li a.episode-link`**

```html
<div class="Wdgt list-server" id="list-server">
  <!-- Thông báo lịch chiếu -->
  <div class="schedule-enhanced">...</div>

  <div class="server clearfix server-group">
    <h3 class="server-name">AnimeVsub</h3>
    <ul class="list-episode tab-pane">

      <li class="episode playing">
        <a class="btn-episode episode-link btn3d active"
           data-id="112710"
           data-hash="gSORDEUd8Fsu5jBFO3v_WNgIYO..."
           data-play="api"
           data-source="du"
           href="https://animevietsub.id/phim/yomi-no-tsugai-a5920/tap-01-112710.html"
           title="Tập 01">01</a>
      </li>

      <li class="episode">
        <a class="btn-episode episode-link btn3d"
           data-id="112835"
           data-hash="ct-zoDoAIYgJermiC9uSHEOye6_..."
           data-play="api"
           data-source="du"
           href="https://animevietsub.id/phim/yomi-no-tsugai-a5920/tap-02-112835.html"
           title="Tập 02">02</a>
      </li>

    </ul>
  </div>
</div>
```

**Attributes quan trọng:**

| Attribute | Ví dụ | Dùng để |
|-----------|-------|---------|
| `href` | `.../tap-01-112710.html` | URL tập |
| `title` | `Tập 01` | Tên hiển thị |
| `data-id` | `112710` | Episode ID |
| `data-hash` | `gSORD...` | Hash để gọi AJAX lấy video |
| `data-play` | `api` | Loại player |
| `data-source` | `du` | Tên server |

---

## Video Extraction — `window.PLAYER_DATA`

Được nhúng **inline** trong `<script>` của play page (xác nhận từ `playvideo.html`):

### Case 1: `playTech = "iframe"` (server DU — phổ biến nhất)

```javascript
window.PLAYER_DATA = {
    "_fxStatus": 1,
    "success": 1,
    "title": "AnimeVsub",
    "link": "https://storage.googleapiscdn.com/player/bcb8ce57be0debb7ca8ea044666c348f8367ddfc7a6306f9067914d68caa1585?nextName=02&nextUrl=...",
    "playTech": "iframe",
    "img": "https://cdn.animevietsub.id/data/banner/.../animevsub-ne7rozVS3S.jpg",
    "episode_id": "112710"
};
```
→ `link` là **string URL** → follow URL đó, regex tìm `.m3u8`

### Case 2: `playTech = "api"` hoặc `"all"`

```javascript
window.PLAYER_DATA = {
    "link": [
        {"file": "https://stream.example.com/hls/video.m3u8", "type": "hls", "label": "720p"},
        {"file": "https://stream.example.com/hls/video_1080.m3u8", "type": "hls", "label": "1080p"}
    ],
    "playTech": "api"
};
```
→ `link` là **JSON Array** → parse từng item, dùng `PlaylistUtils` nếu HLS.
→ **CRITICAL**: Khi `playTech = "api"` mà `link` là string → đó là thông báo lỗi API key (không phải URL).

### Case 3: `playTech = "embed"`

```javascript
window.PLAYER_DATA = {
    "link": "https://player.example.com/embed/abc123",
    "playTech": "embed"
};
```
→ `link` là string URL direct

### JS fallback khi PLAYER_DATA không có

```javascript
var _epHash = 'vSGeEnEdvclqFniNG55GDXrLxRCr4AsDt...';  // từ a[data-hash]
var _epID   = 112710;
AnimeVsub(_epHash, filmInfo.filmID);  // AJAX call fallback
```

### filmInfo variables (trên play page)

```javascript
filmInfo.episodeID = parseInt('112710');
filmInfo.filmID    = parseInt('5920');
filmInfo.filmVIEWED = parseInt('183,571');
filmInfo.playTech  = 'auto';
filmInfo.isAdult   = parseInt('0');
filmInfo.slug      = 'https://animevietsub.id/phim/yomi-no-tsugai-a5920/';
```

---

## AJAX Endpoints

```
POST /ajax/all                          — fallback lấy video data
GET  /ajax/get_episode?filmId=X&episodeId=Y — lấy episode XML
POST /ajax/report-error                 — báo lỗi anime
```

---

## Servers

| Server | data-source | Ghi chú |
|--------|------------|---------|
| AnimeVsub (DU) | `du` | Primary, `window.PLAYER_DATA` inline |
| HDX(ADS) | - | Backup, lazy-load qua `LoadLinksBackup(episodeId)` |

---

## Phân trang

### Latest (`/anime-moi/`)
```
Trang 1 : /anime-moi/
Trang n : /anime-moi/trang-{n}.html
```

### Popular (`/anime-bo/`)
```
Trang n : /anime-bo/page/{n}/
```

Next page selector: `a.next.page-numbers, .pagination a.next`

---

## Search

Form trên trang dùng `method="post"`:
```html
<form method="post" id="form-search" action="tim-kiem/">
  <input type="text" name="keyword" />
</form>
```
→ `POST /tim-kiem/` body: `keyword={query}`

JSON-LD cũng có pattern GET: `/tim-kiem/{keyword}/` nhưng form thực tế dùng POST.

---

## Breadcrumb

```html
<ol class="breadcrumb">
  <li>...<span>Trang chủ</span></li>          <!-- bỏ qua -->
  <li>...<span>Anime bộ</span></li>
  <li>...<span>Shounen</span></li>
  <li>...<span>Fantasy</span></li>
  <li>...<span>Adventure</span></li>
  <li>...<span>Action</span></li>
  <li>...<span>Song Mệnh Cõi Hoàng Tuyền</span></li>  <!-- bỏ qua: tên phim -->
  <li class="active"><span>Thông tin</span></li>        <!-- bỏ qua: active -->
</ol>
```

Có thể lấy genre từ breadcrumb (bỏ 1 đầu + 2 cuối), nhưng `ul.InfoList li:contains(Thể loại) a` chính xác hơn.

---

## Lưu ý quan trọng

1. **Detail page (`/phim/{slug}/`) KHÔNG có `#list-server`** — phải load play page để lấy episode list.
2. **Link đến play page** từ detail: `li.AAIco-adjust.latest_eps a` (tập mới nhất) hoặc `a.watch_button_more`.
3. **`window.PLAYER_DATA.link` là union type** — String (iframe/embed) hoặc JSON Array (api/all). Luôn dùng `JsonElement`.
4. **Khi `playTech = "api"` và `link` là String** — đó là thông báo lỗi, không phải URL.
5. **Cloudflare** — bắt buộc `network.cloudflareClient`.
6. **InfoList selectors** dùng `ul.InfoList li.AAIco-adjust:contains(...)` — có `<strong>` bên trong nhưng Jsoup `:contains()` vẫn match.
7. **CDN ảnh**: `cdn.animevietsub.id`, không phải domain chính.
8. **Pagination anime-moi** dùng `/trang-{n}.html` khác với anime-bo dùng `/page/{n}/`.
