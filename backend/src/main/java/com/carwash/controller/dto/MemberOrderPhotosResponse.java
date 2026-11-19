package com.carwash.controller.dto;

import java.util.List;

/** 會員查看自己預約的洗車前照片與店家留言 */
public record MemberOrderPhotosResponse(OrderMessageResponse message, List<OrderPhotoResponse> photos) {
}
