# 09 — Thay đổi so với đặc tả ban đầu

> **Mục đích của file này:** hội đồng hay hỏi *"vì sao em làm khác đặc tả ban đầu"*. Có sẵn văn bản
> này thì trả lời được bằng lý do kỹ thuật cụ thể thay vì nói chung chung.
>
> **Phần B là phần ăn điểm** — nó cho thấy sinh viên tự soát ra lỗi trong chính thiết kế của mình
> trước khi viết code, chứ không phải sửa chữa chắp vá khi chạy hỏng.

**Cập nhật lần cuối:** 11/08/2026

---

## A. Đổi quy ước — theo quyết định của người làm đồ án

### A1. Bỏ luật viết code "dễ đọc bắt buộc"

Bản đặc tả đầu tiên cấm Lombok, cấm Stream API, bắt dùng vòng `for` thuần kể cả ngoài phần thuật
toán, với lý do "để giảng lại được trước hội đồng".

Nay viết như một lập trình viên Java bình thường. Chỉ còn **ba điều cấm**, và cả ba đều **không phải
quy tắc phong cách** mà là đúng/sai:

| Cấm | Vì sao |
|---|---|
| Import OR-Tools vào `optimization/heuristic/` | Package đó là bản tự cài đặt dùng làm mốc so sánh. Lẫn thư viện vào là mất ý nghĩa so sánh. Xem A3 |
| `float` ở bất kỳ đâu | Tiền dùng `BigDecimal`, tọa độ và khoảng cách dùng `double` |
| Gọi OSRM / Repository trong vòng lặp thuật toán | 2-opt gọi hàm khoảng cách hàng nghìn lần, mỗi lần một HTTP request là treo chương trình |

Ràng buộc thật sự vẫn giữ nguyên: **phải giảng lại được từng bước phần `service/optimization/` bằng
tiếng Việt.** Nhưng đó là yêu cầu về kết quả, không phải về cú pháp — một chuỗi Stream rõ ràng vẫn
giảng được, còn một vòng `for` lồng ba lớp thì chưa chắc.

### A2. Đổi toàn bộ định danh sang tiếng Anh

Tên bảng, tên cột, entity, biến, method, giá trị enum, URL, tên lớp trong `service/optimization`.

Giữ nguyên: comment trong code viết **tiếng Việt không dấu**, chuỗi hiển thị ra giao diện viết
**tiếng Việt có dấu** (mỗi enum có trường `displayName`).

Lý do: đây là quy ước của một dự án phần mềm thật. Bảng `orders` thì entity là `Order`, cột
`total_weight` thì thuộc tính là `totalWeight`.

Đợt đổi tên này để lại đúng **một chỗ sót**, phát hiện khi làm CN-00-04: `docs/04` vẫn ghi tiêu chí
nghiệm thu là gõ URL `/quan-tri/san-pham`. Đã sửa thành `/admin/products`.

---

### A3. Dùng OR-Tools làm bộ giải chính, giữ bản tự cài đặt làm mốc so sánh

> Phần "giữ bản tự cài đặt" đã bị thay bởi **A7**: hai bộ giải tự cài đặt đã xóa.

**Đây là thay đổi lớn nhất về mặt định hướng của đồ án. Chuẩn bị kỹ câu trả lời cho mục này.**

Đặc tả ban đầu cấm tuyệt đối mọi thư viện VRP, với lý do "tự cài đặt là phần đóng góp học thuật".
Nay đổi thành: **hai bộ giải cùng tồn tại**, cắm vào cùng một interface `RoutingAlgorithm`.

| | Trước | Nay |
|---|---|---|
| Hệ thống chạy bằng | NN + 2-opt tự viết | **OR-Tools** |
| NN + 2-opt tự viết | Là sản phẩm | Là **mốc so sánh** ở chương 4 |
| Số mốc so sánh | 2 (A, B) | 3 (A, B, **C = OR-Tools**) |

**Vì sao đổi.** Con số quyết định nằm ngay trong `07-thuc-nghiem.md`: NN+2-opt cách lời giải
tốt nhất khoảng 10–25%, OR-Tools khoảng 0–5%. Chênh nhau khoảng 15 điểm phần trăm. Sản phẩm
bàn giao cho Minh Phú không có lý do gì để chạy bằng bản kém hơn khi bản tốt hơn chỉ là một
dependency.

**Cái gì mất đi.** Không còn nói được câu "em tự cài đặt hoàn toàn". Đây là mất mát thật,
đã cân nhắc và chấp nhận.

**Cái gì được thêm.** Chương thực nghiệm mạnh lên chứ không yếu đi, vì trước đây bản tự viết
không có gì để so ngoài chính nó. Nay có ba con số: hơn cách làm thủ công bao nhiêu, còn kém
lời giải tốt bao nhiêu, và vì sao kém. Câu trả lời "vì 2-opt chỉ sắp lại thứ tự bên trong một
tuyến, không sửa được cách chia đơn cho xe" chỉ chứng minh được khi có mốc C.

**Rào giữ cho việc so sánh còn ý nghĩa.** Package `optimization/heuristic/` cấm import
OR-Tools, có hook kiểm tra tự động chặn. Nếu thư viện lẫn vào đó thì hai
cột số không còn độc lập, và cả chương 4 mất giá trị.

**Đã kiểm chứng trước khi quyết.** `OrToolsSmokeTest` chạy trên chính máy phát triển
(Windows 11, JDK 23) — nạp được thư viện native, giải bài CVRP 4 điểm 2 xe ra đúng đáp số
tính tay 8000 m trong 1,5 giây. Không đổi kế hoạch dựa trên giả định là thư viện sẽ chạy được.

**Thứ tự làm không đổi:** tuần 6–7 vẫn viết NN rồi 2-opt trước, tuần 7 mới cắm OR-Tools vào.
Làm ngược lại thì lúc bản tự viết ra số lạ sẽ không biết là thuật toán yếu hay code sai.

### A4. Điều phối viên được **thêm mới** khách hàng, dù danh mục là "chỉ xem"

**Mâu thuẫn trong đặc tả gốc.** `docs/01` xếp toàn bộ danh mục là **"chỉ xem"** với điều phối viên.
Nhưng `docs/04` lại có **CN-02-10 — thêm khách hàng ngay trong màn hình tạo đơn**, và người tạo đơn
chính là điều phối viên. Hai chỗ này không thể cùng đúng.

**Quyết:** giữ CN-02-10, mở một ngoại lệ hẹp cho ma trận phân quyền.

**Vì sao chọn hướng này.** Khách gọi điện đặt hàng lần đầu là tình huống thật và thường gặp — lúc đó
điều phối viên đang gõ dở đơn, khách đang chờ máy. Bắt họ dừng lại, gọi quản trị viên thêm khách,
rồi quay lại gõ đơn từ đầu là biến một cuộc gọi hai phút thành mười phút. Đơn hàng bắt buộc phải trỏ
tới một khách có tọa độ (BR01-05, CBR-07) nên không có đường vòng nào khác.

**Ngoại lệ được bó hẹp hết mức** — đây là phần cần nói rõ khi hội đồng hỏi:

| Điều phối viên | Được / Không |
|---|---|
| `POST /orders/quick-customer` (hộp thoại trong màn tạo đơn) | **Được** — chỉ thêm mới |
| Gửi kèm `id` để sửa khách đang có qua đường đó | Không — `id` bị ép về `null`, hệ thống tạo bản ghi mới |
| Gửi kèm `status=INACTIVE` | Không — ép `ACTIVE`, không cho tự chọn |
| `/admin/customers/create`, `/admin/customers/{id}/edit`, `/admin/customers/save` | Không — **403** |
| `/admin/customers/{id}/toggle-status` (ngừng dùng khách) | Không — **403** |

Đã kiểm chứng đúng năm dòng trên bằng cách gửi thẳng dữ liệu lên máy chủ, không qua giao diện:
gửi `id=6&status=INACTIVE` thì hệ thống tạo khách **mới** ở trạng thái `ACTIVE`, khách #6 giữ nguyên
tên và trạng thái cũ.

**Được và mất.** Được: đúng quy trình làm việc thật, và CN-02-10 không phải cắt. Mất: ma trận phân
quyền không còn phát biểu gọn được thành một câu "danh mục là chỉ xem" — phải nhớ thêm ngoại lệ này.
Đổi lại thì nó nằm ở đúng một đường dẫn, đọc `OrderController.quickAddCustomer()` là thấy hết.

Hộp thoại này **cố ý không có bản đồ ghim tay**, chỉ tìm tọa độ theo địa chỉ hoặc gõ tay hai ô.
Lý do là kỹ thuật: `chon-toa-do.js` gắn cứng vào ba ô `address` / `latitude` / `longitude` của chính
trang, sửa nó thành dùng chung được thì phải sửa cả màn hình khách hàng và màn hình kho đang chạy tốt.
Muốn ghim tay chính xác thì vào màn hình Khách hàng sửa lại sau — thao tác đó không gấp như lúc
đang nghe điện thoại.

---

### A5. Bổ sung quản lý tồn kho thành phẩm — lỗ hổng bỏ sót trong đặc tả gốc

**Đặc tả gốc không có tồn kho.** `Product` chỉ có `weight_per_box`, `volume_per_box`, `unit_price`.
Luồng đơn hàng kiểm đúng một thứ: đơn có vượt sức chứa xe lớn nhất không (BR02-05). Không ở đâu hỏi
*kho có đủ hàng không*.

Hậu quả: khách gọi đặt 220 thùng → nhập đơn → duyệt → phân tuyến → gửi email hẹn giờ cho khách →
tài xế ra kho chất hàng → **phát hiện kho còn 80 thùng**. Lúc đó tuyến đã chốt, ETA đã gửi đi.

**Chỗ chí tử nằm trong chính `docs/00`:** phần Bốn tác nhân viết khách *"quen gọi điện để vừa đặt
vừa hỏi giá, **hỏi hàng còn không**"*. Đặc tả nói thẳng rằng điều phối viên cần biết tồn kho để trả
lời điện thoại — rồi hệ thống không cho họ biết. Hai chỗ này đọc cạnh nhau là thấy ngay.

**Không trái mục Ngoài phạm vi.** Mục đó loại trừ *"quản lý sản xuất, tồn kho **nguyên vật liệu**"*
— nguyên vật liệu, không phải thành phẩm. Tồn kho thành phẩm chưa bị loại trừ ở đâu cả, nó chỉ bị
**bỏ sót**. Sản xuất và nguyên vật liệu vẫn ngoài phạm vi.

**Quyết:** thêm `CN-01-10` và `CN-01-11`, một cột `products.stock_boxes` và một bảng `stock_movements`.

#### Bốn quyết định thiết kế cần giải thích được

**1. Lưu một con số, không lưu ba.** `stock_boxes` là số thùng *còn rảnh*. Hai con số kia suy ra
được: `đã cam kết` đếm từ `order_items` của đơn `APPROVED`/`ROUTED`/`DELIVERING`, `trong kho` là
tổng hai số. Số nào suy ra được thì không lưu — lưu là thêm một chỗ có thể lệch, và phải nhớ cập
nhật ở mọi bước chuyển trạng thái.

**2. Sổ kho chỉ ghi thêm.** Ghi sai thì ghi **bút toán đảo**, không sửa, không xóa. Ba lý do ở
`docs/02` bảng 17. Lý do mạnh nhất: xóa một dòng sổ là vi phạm thẳng **CBR-17**, mà đồ án đã áp
CBR-17 cho sản phẩm, xe, khách hàng, tài khoản — kho lại cho xóa cứng thì hệ thống tự mâu thuẫn.

**3. Trừ kho lúc duyệt đơn, không lúc tài xế lấy hàng.** Từ lúc duyệt, số hàng đó đã thuộc về đơn:
khách khác gọi đến thì không được hứa nữa. Trừ lúc lấy hàng thì giữa duyệt và lấy hàng hệ thống vẫn
tưởng hàng còn rảnh, và sẽ cho duyệt tiếp một đơn thứ hai bằng chính số hàng đó.

Đối xứng lại: lúc **tạo** đơn chỉ cảnh báo, vẫn lưu được. Giữ chỗ cho đơn chưa duyệt thì phải nhớ
nhả chỗ khi đơn bị hủy, và quên nhả là nguồn sai số kinh điển của mọi hệ tồn kho.

**4. Số thùng một đơn đang giữ được đếm từ SỔ KHO, không đọc từ dòng hàng của đơn.** Ba hậu quả,
cả ba đều có lợi: `updateOrder` gọi `getItems().clear()` trước khi dựng lại danh sách nên số lượng
cũ đã mất khỏi bộ nhớ — đọc từ sổ thì không cần chụp ảnh trước; gọi hai lần không hỏng gì vì lần
hai thấy cam kết đã bằng 0; và hủy một đơn chưa từng duyệt cũng không hoàn kho oan.

#### Số dư đầu kỳ — một giả định phải nói rõ

Tồn kho được thêm vào khi CSDL đã có sẵn năm sản phẩm và hàng trăm đơn, một số đơn đang ở trạng
thái đã duyệt tức là **đang giữ hàng**. `StockOpeningSeeder` (chạy sau `HistorySeeder`) làm hai
bước trong **một giao dịch**: ghi tồn đầu kỳ bằng số thùng *vật lý* trong kho, rồi trừ ngay phần
các đơn đang giữ.

Nhờ bước hai, đơn cũ hành xử y hệt đơn mới: hủy hoặc giao thất bại thì hoàn đúng số thùng đó về
kho. Không có bước hai thì chúng là một nhóm đơn đặc biệt không tham gia tồn kho, và `trong kho`
sẽ phóng lên (839 thay vì 800 với SP001) — đúng kiểu con số phải giải thích vòng vo khi vấn đáp.

**Không dựng lại mười ngày đơn hàng lịch sử thành các dòng xuất kho.** Đó là dữ liệu sinh ra trước
khi hệ thống theo dõi tồn kho, dựng lại cũng không dựa trên lần nhập kho thật nào. Mọi hệ thống
thật đều làm đúng thế khi đi vào hoạt động: chốt một con số ngày khai trương rồi ghi sổ từ đó.
Câu hỏi *"sao đơn tháng trước không trừ kho"* có câu trả lời sẵn, và nó là câu trả lời đúng chứ
không phải chống chế.

#### Phân quyền cố ý khác danh mục

Ma trận `docs/01` cho điều phối viên **chỉ xem** danh mục. Tồn kho tách khỏi quy tắc đó: nhập kho
là việc *vận hành* làm hàng ngày, giống đơn hàng chứ không giống danh mục. Nhưng *sửa lại* số tồn —
kiểm kê, hoàn tác — thì chỉ quản trị viên: người gõ số hàng ngày không nên là người được âm thầm
viết lại con số đó. Gõ nhầm 500 thành 5000 thì cách chữa đúng là báo lên để kiểm kê có lý do ghi
sổ, không phải tự kéo con số về.

Vì lý do đó **Tồn kho là một mục menu riêng**, không nhét vào menu Danh mục — gộp vào một chỗ là
mở đường cho nhầm lẫn về quyền.

#### Không đụng một dòng nào trong `service/optimization/`

Thuật toán chỉ nhận đơn `APPROVED` và không cần biết tồn kho tồn tại. UC03 và UC08 — hai phần làm
nên giá trị học thuật — rủi ro bằng không. Đây là lý do chính khiến việc bổ sung này đáng làm ở
giai đoạn muộn của đồ án.

#### Giới hạn đã biết, nói trước cho đỡ bị hỏi bất ngờ

| Giới hạn | Vì sao chấp nhận |
|---|---|
| Số tồn chỉ đúng nếu có người nhập kho | Chức năng Kiểm kê là van cứu khi số liệu lệch, nhưng nó là van, không phải nguồn dữ liệu |
| Số thùng còn rảnh hiện trên form tạo đơn chỉ là **tham khảo** | Hai đơn chưa duyệt cùng lúc đều thấy cùng một con số. Cửa chặn thật ở bước duyệt — có chủ ý, xem quyết định 3 |
| Không có lô sản xuất, hạn dùng, nhiều kho | Ngoài phạm vi. Nhiều kho còn là bài toán MDVRP, khác hẳn |

### A6. Bỏ ghi đè địa chỉ giao cho riêng từng đơn

Bản gốc (BR02-07, BR02-08) cho điều phối viên tích ô *"Ghi đè địa chỉ cho riêng đơn này"* rồi
xác định lại tọa độ trên bản đồ. Đã bỏ: địa chỉ và tọa độ của đơn **luôn chép từ danh mục khách
hàng**, máy chủ tự chép trong `OrderService` chứ không đọc từ form.

Lý do:

- Khách của Minh Phú là tạp hóa cố định, giao nhờ sang chỗ khác là chuyện hiếm. Đổi lại, ô tích
  đó là cửa để gõ sai địa chỉ mà không ai để ý, và mỗi lần ghi đè là thêm một tọa độ chưa có
  trong `distance_matrix` phải gọi OSRM.
- Chặn ở máy chủ chứ không chỉ ẩn ô trên giao diện: form không còn trường địa chỉ, tọa độ nên
  request gửi tay cũng không đổi được điểm giao.
- Đơn vẫn **chép** địa chỉ sang cột của mình chứ không đọc thẳng từ `customers`: sau này sửa
  danh mục khách thì đơn đã giao không bị đổi theo, báo cáo lịch sử vẫn đúng.

Cần giao chỗ khác thì sửa địa chỉ trong danh mục khách hàng (quản trị viên), rồi mới tạo đơn.

### A7. Bỏ hai bộ giải tự cài đặt, chỉ giữ OR-Tools

Bản trước có ba bộ giải chọn được trên màn hình Phân tuyến: OR-Tools (chính), Nearest Neighbor
và Nearest Neighbor + 2-opt (tự cài đặt, làm mốc so sánh ở chương 4). Đã **xóa hẳn** hai bộ
giải tự cài đặt cùng các test của chúng, theo quyết định của người làm đồ án. Màn hình Phân
tuyến bỏ ô chọn thuật toán, chỉ còn nút **Chạy tối ưu**; tham số `DEFAULT_ALGORITHM` cũng bỏ.

| Thay đổi | Chi tiết |
|---|---|
| Đã xóa | `NearestNeighborSolver`, `TwoOptImprover`, `NN2OptSolver` và 3 lớp test của chúng |
| Giữ lại | `CheapestInsertion` trong `optimization/heuristic/` — màn Sự cố dùng để chèn đơn sang tuyến khác (CN-06-08, đang tắt từ mục A14 nhưng code vẫn giữ) |
| Chức năng bỏ | CN-03-04 (chọn thuật toán), CN-09-03 (bảng so sánh NN với NN + 2-opt) |
| Test bắt buộc | Từ 14 còn 7. Hai ràng buộc sức chứa do `orToolsRespectsBothCapacityDimensions` canh |
| Chương 4 | Còn bảng gap OR-Tools trên 10 bài Augerat (CN-09-02) và hai mốc A, B (CN-03-08). Mất bảng "tự cài đặt so với thư viện" |
| Dữ liệu cũ | Enum `AlgorithmType` vẫn giữ `NN`, `NN_2OPT` làm nhãn cho các dòng đã lưu trong `routes` và `optimization_results`. Không có bộ giải nào phía sau, không hiện ở đâu để chọn |

Câu hội đồng có thể hỏi: *"Vậy em tự cài đặt cái gì?"* Trả lời: mô hình hóa bài toán vào
OR-Tools (hai Dimension sức chứa, `addDisjunction` cho đơn không xếp được), ma trận khoảng cách
OSRM có cache và đối xứng hóa, tính ETA, Cheapest Insertion cho xử lý sự cố, và toàn bộ nghiệp
vụ quanh tuyến (chốt, kéo thả chỉnh tay, giao hàng, sự cố).

### A8. Bỏ nút "Chuẩn bị ma trận khoảng cách"

Nút này (CN-03-05) tính trước ma trận OSRM cho tập điểm của ngày đang xem rồi lưu vào
`distance_matrix`. Đã bỏ nút và endpoint `/routing/prepare-matrix`: với điều phối viên nó là
một nút kỹ thuật khó hiểu, mà bấm **Chạy tối ưu** đã tự làm đúng bước đó (B5 trong
`RoutingService`) — cặp điểm nào chưa có trong bộ nhớ đệm thì lấy từ OSRM, có rồi thì dùng lại.

Bộ nhớ đệm **không đổi gì**. Chứng minh trước hội đồng bằng log: chạy tối ưu hai lần liên tiếp
cùng một ngày, lần hai không có dòng gọi OSRM nào và thời gian chạy ngắn hẳn.

### A9. Form đơn hàng không cho gõ quá số thùng còn rảnh

Bản trước (BR02-18) chỉ hiện chữ đỏ *"sẽ bị chặn khi duyệt đơn"* khi số thùng vượt số còn rảnh,
vẫn để nguyên con số vượt. Giờ ô số thùng **tự kéo về đúng số còn rảnh** và báo *"Chỉ còn N
thùng trong kho. Vui lòng nhập tối đa N."* Đổi sản phẩm sang loại ít hàng hơn cũng kéo về như vậy.

Đây chỉ là chặn trên giao diện cho tiện, **không đổi quyết định 3 của A5**: máy chủ vẫn không
chặn lúc lưu vì đơn chờ duyệt chưa giữ hàng. Hai người tạo hai đơn cùng lúc vẫn cộng lại vượt
kho được, và cửa chặn thật vẫn là bước duyệt (MSG-17).

### A12. Phương án xe cứu hộ phải chọn tài xế

**Vấn đề.** Đặc tả gốc (BR06-06, CN-06-07) chỉ nói điều *xe*, không nói ai lái. Code cũ đổi xe
của tuyến nhưng giữ nguyên tài xế, dù phương án tự ghi nguồn lực cần là *"xe … và một tài xế
rảnh"*. Hệ thống không biết ai đang lái xe cứu hộ, và người đó không thấy tuyến trên điện
thoại. Thêm một lỗi đi kèm: km phát sinh lưu bằng hiệu tổng quãng đường trước và sau khi đổi
xe. Thứ tự điểm không đổi nên hiệu đó luôn bằng **0**, dù màn hình phương án hiện đúng số km
từ kho ra điểm sự cố.

**Đã đổi.**
- Phương án A có ô chọn tài xế bắt buộc: tài xế rảnh trong ngày (cùng luật với gán tài xế ở
  màn Phân tuyến), kể cả tài xế cũ nếu điều phối viên muốn người cũ chạy tiếp
- Tuyến đổi sang tài xế được chọn. Người này thấy tuyến ngay trên màn tài xế
- Gửi NTF-04 cho tài xế mới và tài xế cũ. NTF-04 có trong đặc tả từ đầu nhưng chưa code
- Km phát sinh lấy từ chính phương án, tính lại lúc bấm nút

Sự cố đã xử lý trước khi sửa vẫn giữ km phát sinh 0 trong CSDL.

### A11. Màn tài xế bỏ ô nhập số tiền thực thu

Bản trước (BR05-11, BR05-12) bắt tài xế xác nhận hoặc sửa số tiền thực thu trước khi bấm "Đã
giao", thu lệch thì phải ghi lý do và hệ thống gửi NTF-09. Thực tế ô đó gần như lúc nào cũng
bằng đúng số phải thu, và là thêm một bước cho người đang đứng trước cửa hàng, cầm điện thoại
một tay.

Giờ bấm **"Đã giao xong" nghĩa là đã thu đủ**. Máy chủ tự ghi `collected_amount =
amount_to_collect`, nên tổng tiền cuối tuyến và báo cáo vẫn cộng từ cột này như cũ. Cột
`collection_note` giữ lại cho dữ liệu cũ. Khách trả thiếu thì tài xế báo điều phối ngoài hệ
thống, như khi chưa có phần mềm. Đây là đánh đổi có ý thức: mất khả năng ghi lệch tiền ngay
trong hệ thống, đổi lại thao tác giao hàng còn đúng một nút.

### A10. Hết chỗ thì bỏ đơn ưu tiên thấp trước, đơn đã hoãn được xếp trước

**Vấn đề.** Đặc tả gốc chỉ đòi không im lặng bỏ sót đơn (BR03-13), không nói *bỏ đơn nào*.
OR-Tools đặt tiền phạt bỏ điểm bằng nhau nên khi hết chỗ, nó bỏ đơn tốn đường nhất. Khách
đặt từ sáng sớm nhưng ở xa bị bỏ, khách đặt cuối ngày ở gần được giữ. Dời đơn đó sang hôm sau
thì hôm sau nó vẫn ở xa, rất có thể **lại bị bỏ**, khách bị hoãn mãi.

**Đã đổi.**
- Bảng `orders` thêm `postpone_count`. Tăng khi điều phối viên bấm "Hoãn sang ngày mai" ở
  màn Phân tuyến (nút mới, CN-03-14) và khi đơn bị hoãn lúc giao (đơn tạo lại mang theo số
  lần hoãn của đơn cũ cộng 1)
- Tiền phạt bỏ điểm tính riêng cho từng đơn theo thứ tự: hoãn nhiều lần hơn đứng trước, đặt
  sớm hơn đứng trước (BR03-14, cách tính ở `03` mục 5.3c)
- Đơn chưa xếp được đã hoãn thì không chặn chốt kế hoạch nữa, vì nó đã sang ngày khác

**Không đổi.** Bộ giải vẫn chỉ bỏ đơn khi thật sự hết chỗ: phần cơ sở của tiền phạt giữ
nguyên, mọi đơn `dropPriority = 0` thì tiền phạt y như cũ, nên số liệu benchmark ở `07` không
phải đo lại. Sửa ngày giao ở màn sửa đơn (CN-02-08) **không** tăng `postpone_count`, vì khách
tự xin đổi ngày thì không phải lỗi hết chỗ của công ty.

**Câu trả lời khi bị hỏi "bỏ đơn nào thì công bằng".** Ngày giao là lời hứa với khách. Ai đã
bị lỡ một lần thì lần sau phải được giữ trước, bất kể ở gần hay xa. Muốn vậy, khoảng chênh
tiền phạt phải lớn hơn mọi chênh lệch số km, nếu không bộ giải vẫn đổi khách xa lấy khách gần.

### A13. Màn Theo dõi chia hai cột, mọi màn có tên màn và đường dẫn

**Vấn đề.** Màn Theo dõi xếp bảng của mọi tuyến chồng lên nhau, ngày có năm tuyến thì phải cuộn
dài mới thấy tuyến cần tìm. Ngoài ra chỉ form thêm / sửa có tên màn và đường dẫn, các màn danh
sách thì không, nên chuyển màn không biết mình đang ở đâu.

**Đã đổi (22/11/2026).**
- Màn Theo dõi: bảng tuyến bên trái (mã tuyến, tài xế, đã xử lý, trạng thái, dòng tổng), chi tiết
  **một** tuyến đang chọn bên phải. Bỏ khối "Tổng hợp cả ngày" và các thanh tiến độ — dòng tổng
  của bảng trái đã cho con số đó
- Mọi màn có menu đều có **đường dẫn và tên màn** ở đầu trang (`fragments/page-header.html`),
  trừ hai màn tài xế trên điện thoại, trang đăng nhập và trang tra cứu công khai

**Đã thử rồi bỏ.** Gộp danh sách sự cố vào màn Theo dõi và bỏ mục menu *Sự cố*. Làm xong, dùng
thử thấy không ổn nên trả lại như cũ: *Sự cố* vẫn là mục menu và màn hình riêng.

### A14. Tắt phương án B — màn sự cố chỉ còn tối đa hai phương án

**Vấn đề.** Phương án B (chèn các điểm còn lại vào một tuyến khác đang chạy, CN-06-08) phức tạp hơn
hẳn hai phương án kia, cả khi dùng lẫn khi giảng lại: xe nhận phải ghé vị trí sự cố sang hàng
(mục B12), tuyến nhận bị đánh số lại, cùng lúc hai tài xế và hai nhóm khách bị ảnh hưởng. Đổi lại
nó chỉ hiện ra khi có đúng một tuyến khác đang chạy, còn đủ chỗ trống.

**Đã đổi (22/11/2026).** Màn sự cố chỉ còn **A (điều xe cứu hộ)** và **C (hoãn sang mai)**, tối đa
hai phương án. Không có xe rảnh đủ sức chứa thì chỉ còn C.

Tắt bằng một công tắc `IncidentSolutionService.INSERT_INTO_OTHER_ROUTE_ENABLED = false`, **không xóa
code**:
- `generateOptions` không sinh phương án B, cũng không nạp điểm của các tuyến khác vào ma trận.
- `IncidentService.applySolution` từ chối `B_INSERT_OTHER_ROUTE` nếu có ai gửi thẳng request lên
  (CBR-15), vì giao diện không còn nút đó.
- Code của B, `CheapestInsertion` và test của nó vẫn giữ nguyên. Đổi công tắc thành `true` là bật lại.

Giá trị `B_INSERT_OTHER_ROUTE` vẫn còn trong enum `SolutionType`, vì sự cố đã xử lý bằng B trước đây
vẫn mang giá trị đó trong cột `applied_solution`.

---

## B. Sửa lỗi logic tìm ra khi rà soát đặc tả

Bốn chỗ dưới đây là đặc tả gốc **sai hoặc thiếu**, không phải chuyện phong cách. Đây là phần quan
trọng nhất của tài liệu này.

### B1. Ma trận khoảng cách bất đối xứng làm hỏng công thức 2-opt

**Đã thêm bước B3 — đối xứng hóa ma trận — vào `loadMatrix` trong `docs/03-thuat-toan.md`.**

OSRM trả về khoảng cách theo **đường đi thật**, mà đường một chiều khiến khoảng cách hai chiều khác
nhau: `matrix[A][B] ≠ matrix[B][A]`.

Công thức delta rút gọn của 2-opt — chỉ cộng trừ bốn cạnh thay vì tính lại cả tuyến — **chỉ đúng khi
ma trận đối xứng**. Với ma trận bất đối xứng, phép đảo đoạn còn làm đổi chiều đi của mọi cạnh nằm
bên trong đoạn bị đảo, mà công thức bốn cạnh không tính tới phần đó.

Đã dựng một ma trận phản ví dụ để kiểm chứng: **công thức delta báo giảm 9, nhưng quãng đường thật
của tuyến lại tăng thêm 19.** Nghĩa là thuật toán sẽ "cải thiện" tuyến thành tệ hơn, lặp lại nhiều
lần, và **không báo lỗi gì cả**.

```
B3. DOI XUNG HOA ma tran:
        VOI moi cap (i, j) voi i < j:
            trungBinh   = (maTran[i][j] + maTran[j][i]) / 2
            maTran[i][j] = trungBinh
            maTran[j][i] = trungBinh
```

Đánh đổi: lấy trung bình làm khoảng cách sai lệch đôi chút so với đường thật. Nhưng thà sai vài phần
trăm một cách có kiểm soát, còn hơn để thuật toán tối ưu ngược mà không ai biết.

### B2. Trùng tên biến trong mã giả tính ETA

Mã giả tính ETA dùng chung một tên cho **tham số đầu vào** (số phút bốc dỡ mỗi điểm) và **kết quả
tích lũy** (tổng số phút bốc dỡ tới điểm hiện tại). Chép thẳng vào code là sai toàn bộ giờ dự kiến
giao hàng.

Đã tách thành `loadingMinutesPerStop` và `totalLoadingMinutes`.

### B3. Không có quy tắc nào cho trường hợp thuật toán để sót đơn

**Đã thêm BR03-13, MSG-16 và CN-03-14.**

Nearest Neighbor hoàn toàn có thể **không xếp hết đơn dù tổng sức chứa các xe vẫn còn thừa**. Nguyên
nhân là NN xếp tham lam theo điểm gần nhất, nên một đơn to có thể bị bỏ lại khi mọi xe đều đã nhận
đủ đơn nhỏ.

Đặc tả gốc không nói hệ thống phải làm gì trong tình huống này. Mà **im lặng bỏ sót đơn là lỗi nghiệp
vụ nặng**: điều phối bấm chốt tuyến, màn hình báo thành công, hôm sau khách không nhận được hàng và
không ai biết vì sao.

Nay: màn hình phân tuyến phải hiện rõ danh sách đơn chưa xếp được, kèm MSG-16
*"Còn {0} đơn chưa xếp được vào tuyến nào. Vui lòng chọn thêm xe."*

Đây cũng là **điểm nhấn demo bước 5a** — xem B4.

### B4. Dữ liệu mẫu quá ít nên phần thực nghiệm không chứng minh được gì

**Đã nâng dữ liệu seed từ 5–8 đơn/ngày lên 12–15 đơn/ngày trong `docs/08-du-lieu-mau.md`.**

Lý do là số học thuần túy. Đồ án dùng hai mốc so sánh:

- **Mốc A** — mỗi đơn một chuyến khứ hồi từ kho (mô phỏng cách làm hiện tại của doanh nghiệp)
- **Mốc B** — giữ nguyên cách chia đơn cho xe, chỉ đổi thứ tự giao

Mốc B mới là mốc chứng minh **đóng góp riêng của thuật toán sắp thứ tự**. Nhưng với tuyến chỉ có
**2 điểm giao**, quãng đường `kho → A → B → kho` và `kho → B → A → kho` **bằng đúng nhau**. Nghĩa là
Mốc B luôn cho mức giảm **0%**, bất kể thuật toán tốt đến đâu.

Với 5–8 đơn chia cho 2–3 xe, phần lớn tuyến chỉ có 2 điểm. Phần thực nghiệm sẽ ra một bảng số liệu
trông có vẻ đầy đủ nhưng không chứng minh được điều gì.

Kèm theo hai thay đổi nữa trong cùng file:

- **Viết lại kịch bản demo thành 3 chặng (bước 5a, 5b).** Cố ý **giữ lại** việc NN để sót đơn làm
  điểm nhấn, thay vì chỉnh dữ liệu cho chạy trơn tru. Đây là câu trả lời vấn đáp mạnh nhất: cho hội
  đồng thấy sinh viên hiểu **giới hạn** của thuật toán mình cài, không chỉ biết nó chạy được.
- `docs/07-thuc-nghiem.md` nới kỳ vọng gap benchmark Augerat thành **10–25%** sau 2-opt, kèm cảnh báo
  ngược: **gap dưới 5% gần như chắc chắn là code sai**, hay gặp nhất là quên chặng cuối về kho. Thêm
  3 hạn chế vào mục 4.7.

---

### B5. Hai đơn cùng một chỗ bị tính hai lần bốc dỡ

Phát hiện ngày 27/10/2026 khi chạy thật. Tạp hóa Đức Lợi có hai đơn trong ngày 28/10, xếp cạnh
nhau trong tuyến, chặng giữa hai đơn **0,00 km**, nhưng ETA lệch nhau đúng **15 phút** (08:31
và 08:46). Nguyên nhân: công thức gốc nhân thời gian bốc dỡ với **số đơn** đã giao (`i`), mà
ngoài thực tế xe dừng **một lần** và dỡ cả hai đơn. Khách nhận hai email báo hai giờ cho cùng
một lần giao, và mọi điểm phía sau bị đẩy muộn thêm 15 phút.

Đã đổi sang đếm **số chỗ dừng** đã dỡ xong: chặng 0 m thì không tăng bộ đếm. Nhận biết "cùng
chỗ" bằng chặng 0 m trong ma trận chứ không so tọa độ, để `routing-arrange.js` (chỉ có ma trận)
xem trước kéo thả ra đúng con số mà máy chủ lưu.

Test chặn tái phát: `ordersAtSameLocationShareOneEtaAndOneLoadingTime`.

Giới hạn còn lại: hai đơn cùng khách **không** đứng cạnh nhau trong tuyến (thuật toán chen một
điểm khác vào giữa) thì vẫn là hai lần dừng. Thực tế khó xảy ra vì khoảng cách giữa chúng bằng
0 nên cả NN, 2-opt lẫn OR-Tools đều có lợi khi xếp chúng liền nhau.

### B6. Chốt kế hoạch ngày mai làm khóa xe của mọi ngày

Phát hiện ngày 28/10/2026 khi chạy thật. Bản gốc (BR04-08) đặt xe sang `IN_USE` **ngay lúc chốt
tuyến**, còn CBR-05 chỉ cho xe `AVAILABLE` vào phân tuyến. Hôm nay 28/10 chốt kế hoạch cho cả 5
xe ngày 29/10 thì 5 xe cùng hiện "Đang chạy" dù vẫn nằm trong kho, và màn hình phân tuyến ngày
30/10 **không còn xe nào để chọn**. Nghĩa là hệ thống chỉ lập kế hoạch được cho đúng một ngày
tiếp theo — trong khi đơn của khách vẫn đặt trước nhiều ngày.

Gốc của lỗi: một cờ `status` trên xe đang phải trả lời **hai câu hỏi khác nhau**:

| Câu hỏi | Trả lời bằng gì sau khi sửa |
|---|---|
| Lúc này xe đang ở đâu — kho, ngoài đường hay xưởng? | `vehicles.status`: `IN_USE` chỉ đặt khi tài xế **xác nhận nhận hàng** (xe thật sự rời kho), về `AVAILABLE` khi tuyến hoàn thành |
| Ngày D xe đã có lịch chưa? | Tra bảng `routes`: xe có tuyến `CONFIRMED` / `IN_PROGRESS` / `INCIDENT` trong ngày D thì đã bận ngày D |

Phân tuyến ngày D giờ lấy mọi xe **trừ** xe `MAINTENANCE` và xe đã bận ngày D (CBR-05 viết lại).
Một xe được chốt cho cả 29 lẫn 30 mà vẫn "Sẵn sàng" ở kho hôm nay. Toàn bộ logic gom vào
`VehicleService` để mọi chỗ dùng đến (phân tuyến, chốt, hủy, nhận hàng, hoàn thành, cứu hộ)
cùng một định nghĩa.

**Trường hợp khó: xe đã chốt cho ngày 29 và 30, rồi hỏng giữa đường ngày 29.**

1. Sự cố ngày 29 xử lý như cũ: BR06-14 đưa xe sang `MAINTENANCE`, điều phối chọn phương án A/B/C.
2. Tuyến đã chốt ngày 30 của xe đó **vẫn giữ nguyên** — hệ thống không tự hủy, vì có thể xe sửa
   kịp trong đêm, và tự hủy là tự đẩy hàng loạt đơn về hàng chờ sau lưng điều phối viên.
3. Nhưng nó không thể lặng lẽ chạy tiếp: màn hình phân tuyến hiện cảnh báo trên tuyến đó,
   màn hình tài xế báo xe đang bảo trì, và máy chủ **chặn "Xác nhận nhận hàng"** khi xe đang
   `MAINTENANCE`. Tuyến nháp dùng xe bảo trì cũng không chốt được.
4. Điều phối viên chọn một trong hai: hủy tuyến ngày 30 (đơn về `APPROVED`, BR04-09) rồi chạy lại
   phân tuyến bằng xe khác; hoặc chờ quản trị viên chuyển xe về "Sẵn sàng" sau khi sửa xong.
5. Xe cứu hộ ngày 29 (phương án A) được phép là xe chỉ có lịch ngày 30 — điều kiện là đang ở kho
   và chưa có tuyến trong ngày 29.

Dữ liệu cũ: các xe đã bị đặt `IN_USE` theo quy tắc cũ mà tuyến chưa chạy thì vẫn hiện "Đang
chạy" cho tới khi tuyến của chúng hoàn thành, và quản trị viên không đổi tay được (BR01-04).
Dọn một lần bằng câu `UPDATE` đưa về `AVAILABLE` những xe không có tuyến `IN_PROGRESS` /
`INCIDENT` nào.

### B7. Tài xế giao xong chuyến sáng không nhận được chuyến chiều

Phát hiện ngày 28/10/2026 khi chạy thật. Ba tài xế giao xong tuyến buổi sáng, sau đó phát sinh
thêm đơn trong ngày. Chạy phân tuyến lại thì ô chọn tài xế chỉ còn một người: CBR-06 bản gốc
(*"một tài xế tối đa một tuyến trong cùng ngày"*) đếm cả tuyến **đã hoàn thành**. Xe thì vẫn
chọn được, vì giao xong là xe về kho. Kết quả là xe rảnh mà không có người lái.

Đã sửa ba chỗ, vì chỉ nới quy tắc thì hai chỗ còn lại hỏng theo:

| Chỗ | Trước | Sau |
|---|---|---|
| CBR-06 (`RoutePlanService`) | Mọi tuyến trong ngày trừ tuyến hủy đều giữ tài xế | Chỉ tuyến **chưa xong** giữ tài xế; `COMPLETED` và `CANCELLED` thì nhả |
| Màn tài xế (`DeliveryService`) | Lấy đại một tuyến trong ngày — có thể ra tổng kết chuyến sáng, che mất chuyến chiều | Tuyến chưa xong luôn đứng trước; hết chuyến thì hiện chuyến xong gần nhất |
| Giờ xuất phát tính ETA | Luôn là `DEPARTURE_TIME` (08:00), kể cả chuyến xếp lúc 14:00 | Tuyến hôm nay xếp sau 08:00 thì lấy giờ hiện tại; tài xế bấm nhận hàng thì **tính lại ETA từ giờ rời kho thật** |

Dòng thứ ba là cái giá phải trả của dòng thứ nhất: khi một tài xế chạy được hai chuyến, chuyến
thứ hai không bao giờ xuất phát lúc 08:00, và khách nhận email báo *"dự kiến 08:24"* lúc 2 giờ
chiều. Công thức ETA (CBR-13) **không đổi** — chỉ đổi mốc xuất phát, và vẫn gọi đúng
`EtaCalculator` qua `RoutingService.recalculate`, không có công thức thứ hai.

Giới hạn còn lại: email ETA gửi lúc chốt kế hoạch. Tài xế nhận hàng muộn hơn giờ chốt thì trang
`/track` và màn tài xế có giờ mới, còn email đã gửi vẫn mang giờ cũ.

### B8. ETA không đổi suốt chuyến dù tài xế giao trễ

Sau B7, ETA chỉ tính lại **một lần** lúc rời kho. Tài xế trễ 20 phút ở điểm 2 thì điểm 3, 4 vẫn
giữ giờ cũ, khách mở `/track` thấy giờ dự kiến đã qua mà xe chưa tới. Mỗi điểm cộng thêm một
khoản lệch, nên cuối tuyến lệch nhiều nhất.

Sửa (21/11/2026): mỗi lần tài xế cập nhật xong một điểm (giao xong, thất bại, hoãn),
`DeliveryService` gọi `RoutingService.refreshRemainingEta`. Hàm này tính lại các điểm chưa giao,
lấy **điểm vừa cập nhật** làm điểm xuất phát và **giờ bấm nút** làm giờ xuất phát. Vẫn là đúng
`EtaCalculator.assignEta(..., originIndex, ...)` mà màn sự cố đang dùng, không có công thức thứ
hai. Chặng đầu không cộng bốc dỡ vì bấm "Đã giao" là đã dỡ xong (ví dụ số ở `docs/03` mục 9).

Lấy tọa độ của **đơn** vừa giao chứ không lấy GPS lúc bấm nút: GPS có thể không có (BR05-08)
hoặc lệch vài chục mét, mỗi lần lệch là một cặp tọa độ mới phải hỏi OSRM, còn tọa độ đơn thì
đã có trong bảng `distance_matrix` từ lúc phân tuyến.

Không gửi lại email mỗi lần ETA đổi — một tuyến 15 điểm thì khách cuối nhận 14 thư. Khách xem
giờ mới ở `/track`, email chỉ gửi lúc chốt kế hoạch và lúc có sự cố như trước.

### B9. Áp dụng phương án sự cố làm ETA quay về giờ buổi sáng

Tìm ra ngày 21/11/2026 khi rà phần ETA. Màn sự cố **xem trước** phương án thì tính ETA đúng: phương
án A từ chỗ xe hỏng, lúc xe cứu hộ tới nơi; phương án B từ điểm tuyến nhận vừa giao xong, tính từ
bây giờ. Nhưng bấm **áp dụng** thì code gọi `RoutingService.recalculate()`, hàm này tính **cả
tuyến từ kho, từ giờ rời kho buổi sáng**. Ví dụ xe rời kho 08:00, hỏng lúc 09:10 sau khi giao 2
điểm: xem trước báo điểm 3 khoảng 09:50, áp dụng xong lại ghi 09:20 — đúng giờ kế hoạch buổi sáng.
Thư NTF-07 gửi ngay sau đó báo khách *"bị lùi giờ giao… giờ dự kiến mới: khoảng 09:20"*, tức không
lùi chút nào, và là giờ xe cứu hộ còn chưa tới chỗ hỏng.

Sửa: vẫn gọi `recalculate()` để tính lại quãng đường, rồi ghi đè ETA các điểm chưa giao bằng
`IncidentSolutionService.assignRescueEtas` / `assignInsertionEtas`. Hai hàm này dùng **đúng mốc
của bước xem trước** (giờ xe cứu hộ tới nơi tách thành một hàm `rescueArrivalAtIncident` dùng chung
cho cả hai bước), nên giờ trong thư, giờ ở màn Theo dõi và giờ điều phối viên thấy lúc chọn là một.

Lỗi đi kèm, sửa cùng lúc: `currentPositionIndexOf` tra chỉ số ma trận của **mọi** điểm đã giao
trên tuyến ứng viên, nhưng ma trận chỉ nạp các điểm **chưa** giao. Tra ra `null`, ép sang `int`
là `NullPointerException`, nên **màn sự cố báo lỗi 500 ngay khi có một tuyến khác đang chạy đã
giao được một điểm**. Giờ ma trận nạp thêm điểm vừa giao xong của mỗi tuyến ứng viên, và chỉ tra
đúng điểm đó.

Phần thứ tự điểm của phương án B, lộ ra cùng lúc, đã sửa ở mục B10.

### B10. Phương án B áp dụng sai thứ tự đã hiện cho điều phối viên

Tìm ra ngày 21/11/2026 cùng lúc với B9. Có hai chỗ lệch, cùng làm con số trên màn sự cố không khớp
với cái xe chạy thật.

**1. Áp dụng nối các điểm vào cuối tuyến.** Bước xem trước chèn từng điểm vào **vị trí rẻ nhất**
của tuyến nhận (Cheapest Insertion, BR06-07). Nhưng bấm áp dụng thì code chỉ đánh số tiếp sau điểm
cuối, tức nối hết vào cuối tuyến. Thứ tự giao thật khác thứ tự đã hiện, nên km phát sinh và ETA sau
khi áp dụng cũng khác con số điều phối viên dựa vào để chọn.

Sửa: tách phần chèn thành một hàm `IncidentSolutionService.insertAll` mà **cả hai bước cùng gọi**.
Bước áp dụng gọi lại hàm đó qua `planInsertion` để lấy thứ tự, rồi đánh lại số thứ tự các
điểm chưa giao của tuyến nhận theo đúng thứ tự đó. Đánh số qua hai lượt, lượt đầu đặt số âm tạm:
cặp `(route_id, sequence)` đặt `UNIQUE` và MySQL kiểm sau **từng** câu `UPDATE`, nên đánh thẳng sang
số mới thì giữa chừng sẽ có hai điểm cùng một số.

**2. Chèn lên đầu tuyến tính như xe đang ở kho.** Tuyến đưa vào Cheapest Insertion chỉ gồm các điểm
chưa giao, nên vị trí đầu tuyến có điểm trước là **kho**, trong khi xe đang đứng ở điểm vừa giao
xong. Một điểm gần kho có thể được xếp lên đầu dù xe đang ở đầu kia thành phố. Đặc tả
(`docs/03` mục 10, bước B5) đã ghi rõ chèn ở đầu thì lấy *vị trí hiện tại của xe*.

Sửa: đặt điểm vừa giao xong lên đầu tuyến làm **mốc**, gọi Cheapest Insertion với
`lastVisitedIndex = 0` để cấm chèn trước mốc. Cơ chế này `CheapestInsertion` đã có sẵn và đã có
test (`cheapestInsertionPicksCorrectPosition`, trường hợp 2), chỉ là tầng service chưa dùng. Hàng
của điểm mốc đã giao rồi nên không tính vào sức chứa còn lại.

Nhờ cả hai chỗ, **km phát sinh đã hiện bằng đúng hiệu tổng quãng đường của tuyến nhận trước và
sau khi áp dụng**: chặng kho → mốc nằm trong cả hai con số nên trừ nhau thì triệt tiêu. (Từ B12,
km phát sinh gồm thêm đoạn ghé vị trí sự cố, nên bước áp dụng lấy số từ chính kế hoạch chèn.)

Đi kèm: sau khi xếp lại, chỉ điểm đầu tiên chưa giao là `DELIVERING`, còn lại `PENDING`. Trước đây
điểm "đang giao" của tuyến hỏng mang nguyên trạng thái sang, nên tuyến nhận có hai điểm cùng
"đang giao" và `/track` báo hai khách "xe đang tới" cùng lúc.

Còn lệch lúc đó: km phát sinh của phương án B chưa gồm đoạn xe nhận ghé điểm sự cố để sang hàng.
Đã sửa ở mục B12.

### B11. Tuyến xếp trong ngày tính như xe lăn bánh ngay lúc bấm phân tuyến

Sau B7, tuyến của hôm nay xếp sau 08:00 lấy **giờ bấm phân tuyến** làm giờ rời kho. Hai mốc đó
không cùng nghĩa. `DEPARTURE_TIME` là giờ xe **lăn bánh**, khi hàng đã chất xong từ trước. Còn lúc
bấm phân tuyến thì trên xe chưa có gì: tài xế còn phải nhận thông báo, ra kho rồi chất hàng. Xếp
lúc 14:00 mà điểm đầu cách kho 6 km thì ETA ra 14:12, trong khi 14:12 xe còn đang chất hàng.

Sửa (22/11/2026): thêm tham số `DEPOT_PREPARATION_TIME`, mặc định 30 phút. Tuyến của hôm nay
lấy `max(DEPARTURE_TIME, giờ hiện tại + DEPOT_PREPARATION_TIME)`. Tuyến của các ngày sau giữ
nguyên `DEPARTURE_TIME`, vì hàng chất từ trước và đúng 08:00 xe chạy.

- Lấy `max` chứ không chỉ cộng thêm khi đã qua 08:00: xếp lúc 07:50 thì đến 08:00 chỉ còn 10
  phút, không đủ chất hàng, nên giờ lăn bánh là 08:20. Xếp lúc 06:00 thì vẫn là 08:00.
- Không dùng lại `LOADING_TIME`. Tham số đó là thời gian dỡ vài thùng ở **một điểm giao**, còn
  chất cả xe ở kho là việc khác. Gộp làm một thì chỉnh cho đúng cái này lại làm sai cái kia.
- Chuyến thứ hai không cần ước lượng giờ xe về. Xe còn tuyến chưa xong thì không vào được phân
  tuyến (`VehicleService.findSchedulableOn`), nên lúc bấm thì xe chắc chắn đang ở kho.

Công thức ETA (CBR-13) không đổi, `EtaCalculator` không đổi, chỉ đổi mốc xuất phát. Màn kéo thả
lấy mốc xem trước từ cùng hàm `plannedDepartureOn`, nên số xem trước và số lưu vẫn khớp nhau. Khi
tài xế bấm nhận hàng thì vẫn tính lại từ giờ rời kho thật như B7: lúc đó hàng đã lên xe nên
không cộng thêm gì.

Chưa sửa: chốt kế hoạch không tính lại ETA, nên email gửi khách mang mốc của lần bấm phân tuyến
hoặc lần lưu kéo thả gần nhất, chứ không phải mốc lúc bấm chốt.

### B12. Phương án B tính như hàng đã nằm sẵn trên xe nhận

Hàng của các điểm chưa giao đang nằm trên **xe hỏng**. Muốn giao được, xe nhận phải chạy tới vị trí
sự cố, sang hàng, rồi mới quay lại lộ trình. `docs/03` mục 10 đã ghi công thức km phát sinh gồm
đoạn này, nhưng code chỉ chèn thẳng các điểm vào tuyến xe nhận. Hệ quả:

- **Km phát sinh của B thấp hơn thực tế**, trong khi km của A đã gồm đoạn kho → vị trí sự cố. Bảng
  xếp hạng nghiêng về B một cách sai.
- **ETA của B quá sớm**: thiếu thời gian chạy tới chỗ xe hỏng và thời gian sang hàng.
- **Cheapest Insertion có thể xếp một điểm của tuyến hỏng lên trước cả lúc xe nhận lấy được hàng.**

Ví dụ tính tay (test `insertionAfterPickupCountsDetourToIncident`): trên một đường thẳng, kho ở
0, xe nhận vừa giao xong ở M = 4 km, còn điểm X = 6 km, điểm cần chuyển K = 8 km, xe hỏng ở
S = 10 km. Code cũ chèn K vào giữa M và X, báo **4 km** phát sinh. Thực tế xe nhận chạy
M → S → K → X → kho, phát sinh **8 km**.

Sửa (22/11/2026): thêm `CheapestInsertion.insertAllAfterPickup`.

1. Chèn vị trí sự cố **ngay sau** chỗ xe nhận đang đứng (điểm vừa giao xong, chưa giao điểm nào
   thì kho).
2. Chèn từng điểm của tuyến hỏng bằng Cheapest Insertion, **cấm chèn trước vị trí sự cố**.
3. Km phát sinh = tổng quãng đường sau − trước. Tuyến "sau" đi qua vị trí sự cố còn tuyến
   "trước" thì không, nên con số tự gồm đủ ba phần của công thức trong `docs/03`.

Giả định xe nhận ghé vị trí sự cố **ngay**, trước cả các điểm còn lại của chính nó, vì xe hỏng
không thể chờ cả buổi. Cho ghé muộn hơn thì thành bài toán lấy-giao hàng (pickup and delivery),
quá phạm vi đồ án. Nhờ vị trí sự cố đứng đầu, ngay sau khi sang hàng là lúc xe nặng nhất, nên
kiểm tổng sức chứa như cũ là đủ.

ETA của B tính từ vị trí sự cố, mốc = giờ hiện tại + thời gian chạy từ chỗ xe nhận tới vị trí sự
cố + thời gian sang hàng. Thời gian sang hàng tạm lấy `LOADING_TIME`. Phương án A cũng cộng thời
gian sang hàng (trước đây chỉ tính giờ xe cứu hộ tới nơi), để cột "Giờ giao mới" của A và B so
được với nhau. Cả hai dùng chung hàm `IncidentSolutionService.transferDoneAt`, thay cho
`rescueArrivalAtIncident` ở mục B9.

Bước áp dụng lấy km phát sinh từ chính kế hoạch chèn (`planInsertion`), không lấy hiệu tổng quãng
đường tuyến nhận trước và sau nữa. Bảng `route_stops` chỉ chứa đơn hàng, không có điểm sự cố, nên
hiệu đó thiếu đúng đoạn ghé sang hàng.

Giới hạn còn lại:
- `total_distance` của tuyến nhận vẫn chỉ tính kho → các điểm giao → kho, không gồm đoạn ghé sang
  hàng. Phương án A cũng vậy: tuyến đổi sang xe cứu hộ không gồm đoạn kho → vị trí sự cố. Km chạy
  thêm thật của sự cố nằm ở `incidents.extra_distance`.
- Hệ thống không báo cho tài xế tuyến nhận phải ghé vị trí sự cố. Điều phối viên gọi điện báo,
  màn tài xế chỉ hiện thêm các điểm giao.

## C. Chi tiết kỹ thuật phát sinh khi code thật

Những thứ đặc tả viết trên giấy không thể biết trước, chỉ lộ ra khi chạy.

| Chỗ | Vấn đề và cách xử lý |
|---|---|
| `docs/02` | **Hibernate 6 sinh cột `ENUM` native của MySQL** thay vì `VARCHAR`. Không có tham số cấu hình nào tắt được — đã thử `hibernate.type.prefer_native_enum_types`, không ăn. Phải đánh dấu `@JdbcTypeCode(SqlTypes.VARCHAR)` **trên từng trường enum**. Đã thêm câu truy vấn `information_schema` để kiểm còn sót trường nào không |
| `docs/02` | Hệ quả còn lại: Hibernate vẫn sinh **22 CHECK constraint** khóa cứng danh sách giá trị enum, và `ddl-auto=update` **không cập nhật chúng**. Thêm một giá trị enum mới là gặp `ERROR 3819`. Giữ nguyên vì thà hỏng ồn ào còn hơn kiểu `ENUM` native hỏng âm thầm theo chỉ số. Đã ghi cách xử lý bằng `ALTER TABLE ... DROP CHECK` |
| `pom.xml` | Máy dùng JDK 23. Từ JDK 21, javac **không còn tự chạy annotation processor** tìm thấy trên classpath. Thiếu khối `annotationProcessorPaths` thì **Lombok im lặng không sinh getter**, code báo `cannot find symbol` mà không nói lý do |
| `pom.xml` | Hạ Spring Boot **4.1.0 → 3.5.16**. Bản 4.x có nhiều thay đổi phá vỡ, trong khi gần như toàn bộ giáo trình và câu trả lời tra cứu được đều viết cho 3.x |
| `application.properties` | MySQL chạy trong WSL nên đồng hồ máy chủ là **UTC, lệch 7 tiếng** so với giờ ứng dụng ghi vào. Riêng `serverTimezone=` **không đủ** — nó chỉ báo trình điều khiển cách diễn giải giờ. Phải có `forceConnectionTimeZoneToSession=true` thì `NOW()` bên MySQL mới đúng giờ Việt Nam. Chưa sửa thì mọi câu lọc theo `CURDATE()` chạy trong khoảng **0h–7h sáng** sẽ trả về ngày hôm trước |
| `DistanceMatrixService` | Hai đơn cùng tọa độ là hai chỉ số khác nhau trong ma trận nhưng **cùng một khóa** của bảng `distance_matrix`. Bản đầu lưu theo từng ô nên chèn trùng khóa, vi phạm `uk_coordinate_pair`, và nút **Chạy tối ưu ra lỗi 500**. Phát hiện ngày 27/10/2026. Đã gom theo khóa tọa độ trước khi `saveAll` |
| `routing.html`, `incident-detail.html` | Dữ liệu JSON cho JavaScript từng đặt trong `<script type="application/json" th:text=...>`. `th:text` luôn escape `"` thành `&quot;`, mà `<script>` là thẻ *raw text* nên trình duyệt **không giải mã** — `JSON.parse` hỏng, script dừng im lặng. Hậu quả: bản đồ phân tuyến không có ghim, **kéo thả chỉnh tay không chạy**, dù biểu tượng ⠿ vẫn hiện. Phát hiện ngày 28/10/2026. Đã chuyển sang `<div hidden th:text=...>` — thẻ thường thì trình duyệt giải mã đúng, và vẫn được escape nên tên khách không chèn được mã. Không dùng `th:utext` vì tên khách do người dùng nhập |
| CN-04-04 | Ô "Phương án hiện tại" cộng **mọi** tuyến trong ngày, kể cả tuyến đã chốt từ lần chạy trước, rồi đem so với quãng đường của **lần chạy gần nhất** — vốn chỉ gồm các đơn chưa có tuyến. Ngày 29/10/2026 có một tuyến đã chốt 27,38 km và một tuyến nháp 25,21 km: màn hình báo "dài hơn 27,38 km" dù chưa ai chỉnh gì. Đã đổi sang chỉ cộng **tuyến nháp** (đúng tập tuyến lần chạy đó sinh ra, vì mỗi lần chạy xóa nháp cũ và chỉ xếp đơn chưa có tuyến), và ẩn khung so sánh khi không còn tuyến nháp |
| `docs/10-quy-uoc-ky-thuat.md` | Thêm thư mục `security/` vào sơ đồ cấu trúc thư mục |
| `Product.java` | Đơn vị mặc định `"Thung"` → `"Thùng"`. Đây là chuỗi hiển thị ra giao diện nên phải có dấu |
| `docs/04` ↔ `docs/05` | **Hai tài liệu mâu thuẫn nhau và không ai phát hiện suốt 11 tuần.** `docs/05` liệt kê `SCR-10 /tracking` trong bảng màn hình và đặt mục "Theo dõi" vào menu điều phối; `docs/04` không có mục chức năng nào tương ứng. Menu được dựng theo `docs/05`, màn hình không được làm vì `docs/04` không yêu cầu — bấm vào ra **404**. Phát hiện ngày 20/09/2026 do bấm thử menu, không phải do rà tài liệu. Đã làm màn hình và thêm mục **CN-04-11** vào `docs/04` |

---

## D. Những gì **không** đổi

Ghi ra để thấy rõ phạm vi thay đổi là có giới hạn:

- **Phạm vi chức năng**: **87 chức năng bắt buộc** + 11 tùy chọn. So với bản gốc chỉ thêm hai mục: CN-03-14, và CN-04-11 (màn hình `docs/05` đã có sẵn mà `docs/04` bỏ sót — xem mục C)
- **Kế hoạch 12 tuần**: nguyên vẹn
- **Thuật toán tự cài đặt**: vẫn Nearest Neighbor + 2-opt + Cheapest Insertion, viết tay đầy đủ,
  không cắt bớt dòng nào — chỉ đổi vai trò từ sản phẩm sang mốc so sánh (xem A3)
- **18 quy tắc CBR và 95 quy tắc BR**: nguyên vẹn về nội dung
- **16 bảng dữ liệu**: nguyên vẹn về cấu trúc
- **Bảng màu, bố cục màn hình, quy ước hiển thị số liệu**: nguyên vẹn

---

## E. Ba mâu thuẫn đã phát hiện, **chưa** sửa

Ghi ra để người làm đồ án quyết, không tự ý đổi vì cả ba đều dính tới phạm vi.

### E1. Khối lượng công việc vượt quá thời gian

86 chức năng bắt buộc / 12 tuần / một người. Ước lượng thực tế là **18–24 tuần**.

Cần **cắt chủ động trước tuần 8**, đừng đợi tuần 9 mới cắt trong hoảng loạn. Gợi ý cắt ngay: RPT-01,
RPT-02 và toàn bộ mục ○.

### E2. Thứ tự cắt tự mâu thuẫn

`docs/00-tong-quan.md` xếp **UC06 (xử lý sự cố)** vào diện cắt sớm. Nhưng kịch bản demo trong
`docs/08` lại lấy **bước 13 — ba phương án xử lý sự cố** — làm một trong bốn điểm nhấn.

Gợi ý dung hòa: giữ UC06 nhưng làm **phương án A và C trước**, phương án B (Cheapest Insertion) làm
sau nếu còn thời gian.

### E3. Phân quyền danh mục chưa thống nhất — **đã xử lý xong**

Ma trận phân quyền trong `docs/01` cho điều phối viên quyền **"chỉ xem"** danh mục. Nhưng `docs/05`
xếp SCR-02…06 là màn hình của **quản trị viên**.

Đã quyết theo `docs/01`: điều phối viên **xem được** sản phẩm, phương tiện, tài xế, khách hàng, kho
nhưng mọi đường ghi đều trả 403; tài khoản và tham số vẫn chỉ quản trị viên. Đã kiểm 14 địa chỉ.
Sau đó có thêm **một ngoại lệ duy nhất** cho việc thêm mới khách hàng từ màn hình tạo đơn — xem
mục **A4** ở trên.
