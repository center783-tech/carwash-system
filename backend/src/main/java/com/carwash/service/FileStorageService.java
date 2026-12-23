package com.carwash.service;

import org.springframework.web.multipart.MultipartFile;

public interface FileStorageService {

    /** 上傳服務項目封面圖，回傳可公開存取的 URL */
    String uploadServiceImage(MultipartFile file);

    /** 上傳評價附圖 */
    String uploadReviewImage(MultipartFile file);

    /** 上傳會員大頭照 */
    String uploadMemberAvatar(MultipartFile file);

    /** 上傳洗車前照片（車內／車外） */
    String uploadOrderPhoto(MultipartFile file);

    /** 刪除檔案，objectUrl 是 uploadXxx 系列方法回傳的完整 URL；網址必須來自系統自己的紀錄，不能直接用使用者傳入的值 */
    void delete(String objectUrl);

    /** 刪除使用者指定網址的圖片：只接受 FileConstants.API_DELETABLE_BUCKETS 內的檔案 */
    void deleteImage(String objectUrl);
}
