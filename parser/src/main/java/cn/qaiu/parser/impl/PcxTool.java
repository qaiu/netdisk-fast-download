package cn.qaiu.parser.impl;

import cn.qaiu.entity.FileInfo;
import cn.qaiu.entity.ShareLinkInfo;
import cn.qaiu.parser.PanBase;
import cn.qaiu.util.FileSizeConverter;
import io.vertx.core.Future;
import io.vertx.core.json.JsonObject;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * <a href="https://passport2.chaoxing.com">超星云盘</a>
 */
public class PcxTool extends PanBase {

    private static final Pattern TITLE_PATTERN =
            Pattern.compile("<title>([^<]+)</title>");
    private static final Pattern FILENAME_INPUT_PATTERN =
            Pattern.compile("<input id=\"filename\" type=\"hidden\" value=\"([^\"]+)\"");
    private static final Pattern FILESIZE_PATTERN =
            Pattern.compile("['\"]filesize['\"]\\s*:\\s*['\"]([^'\"]+)['\"]");
    private static final Pattern SUFFIX_PATTERN =
            Pattern.compile("['\"]suffix['\"]\\s*:\\s*['\"]([^'\"]+)['\"]");
    private static final Pattern OBJECT_ID_PATTERN =
            Pattern.compile("['\"]objectId['\"]\\s*:\\s*['\"]([^'\"]+)['\"]");
    private static final Pattern CREATOR_PATTERN =
            Pattern.compile("['\"]creator['\"]\\s*:\\s*['\"]([^'\"]+)['\"]");
    private static final Pattern UPLOAD_DATE_PATTERN =
            Pattern.compile("['\"]uploadDate['\"]\\s*:\\s*(\\d+)");
    private static final Pattern THUMBNAIL_PATTERN =
            Pattern.compile("['\"]thumbnail['\"]\\s*:\\s*['\"]([^'\"]+)['\"]");
    private static final Pattern DOWNLOAD_PATTERN =
            Pattern.compile("['\"]download['\"]\\s*:\\s*['\"]([^'\"]+)['\"]");
    private static final Pattern SHARE_ORIGIN_PATTERN =
            Pattern.compile("^(https://pan-yz\\.(?:chaoxing\\.com|cldisk\\.com))/");
    private static final Pattern RESOURCE_DETAIL_PATTERN = Pattern.compile(
            "^https://pan-yz\\.(?:chaoxing\\.com|cldisk\\.com)/v2/external/resourceDetail\\.html\\?");
    private static final Pattern OBJECT_ID_IN_QUERY = Pattern.compile("[?&]objectId=([a-fA-F0-9]{32})(?=[&#]|$)");

    public PcxTool(ShareLinkInfo shareLinkInfo) {
        super(shareLinkInfo);
    }

    public Future<String> parse() {
        String shareUrl = shareLinkInfo.getShareUrl();
        if (shareUrl != null && RESOURCE_DETAIL_PATTERN.matcher(shareUrl).find()) {
            Matcher objectId = OBJECT_ID_IN_QUERY.matcher(shareUrl);
            if (!objectId.find()) {
                fail("该超星分享请在原页面打开");
                return promise.future();
            }
            return parseResourceDetail(objectId.group(1), shareUrl);
        }
        client.getAbs(shareUrl)
                .send().onSuccess(res -> {
                    String body = res.bodyAsString();
                    try {
                        setFileInfo(body);
                        String download = extractDownloadUrl(body);
                        if (download != null && download.contains("fn=")) {
                            completeWithMeta(download, downloadHeaders(shareLinkInfo.getShareUrl()));
                        } else {
                            fail("获取下载链接失败");
                        }
                    } catch (Exception e) {
                        fail("解析文件信息失败: {}", e.getMessage());
                    }
                }).onFailure(handleFail(shareLinkInfo.getShareUrl()));
        return promise.future();
    }

    private Future<String> parseResourceDetail(String objectId, String shareUrl) {
        String apiUrl = "https://contestyd.chaoxing.com/app/files/" + objectId + "/getYunFiles?key=allData";
        client.getAbs(apiUrl).putHeader("Referer", shareUrl).send().onSuccess(response -> {
            try {
                if (response.statusCode() != 200) {
                    fail("未获取到超星下载地址，请在原分享页查看文件");
                    return;
                }
                JsonObject body = response.bodyAsJsonObject();
                JsonObject data = body.getJsonObject("data");
                String download = data == null ? null : data.getString("download");
                if (body.getInteger("result", 0) != 1 || download == null || download.isBlank()) {
                    fail("未获取到超星下载地址，请在原分享页查看文件");
                    return;
                }
                FileInfo fileInfo = new FileInfo();
                fileInfo.setFileId(objectId);
                fileInfo.setPanType(shareLinkInfo.getType());
                fileInfo.setFileName(data.getString("filename"));
                Long size = data.getLong("length");
                if (size != null) {
                    fileInfo.setSize(size);
                    fileInfo.setSizeStr(FileSizeConverter.convertToReadableSize(size));
                }
                shareLinkInfo.getOtherParam().put("fileInfo", fileInfo);
                completeWithMeta(download.replaceFirst("^http://", "https://"), downloadHeaders(shareUrl));
            } catch (Exception e) {
                fail("未能读取超星文件详情，请在原分享页查看文件");
            }
        }).onFailure(handleFail(apiUrl));
        return promise.future();
    }

    /** 从分享页来源构造下载头，供解析和直链缓存命中时复用。 */
    public static Map<String, String> downloadHeaders(String shareUrl) {
        if (shareUrl == null) {
            return Map.of();
        }
        // 与浏览器跨站下载时发送的来源一致，避免把分享页查询参数带给下载器。
        Matcher shareOrigin = SHARE_ORIGIN_PATTERN.matcher(shareUrl);
        return shareOrigin.find() ? Map.of("Referer", shareOrigin.group(1) + "/") : Map.of();
    }

    /**
     * 从HTML中提取download链接
     */
    private String extractDownloadUrl(String html) {
        Matcher matcher = DOWNLOAD_PATTERN.matcher(html);
        if (matcher.find()) {
            return matcher.group(1);
        }
        return null;
    }
    
    /**
     * 从HTML中提取文件信息并设置到shareLinkInfo
     */
    private void setFileInfo(String html) {
        try {
            FileInfo fileInfo = new FileInfo();
            
            // 提取文件名：从<title>标签或文件名input
            String fileName = extractByRegex(html, TITLE_PATTERN);
            if (fileName == null) {
                fileName = extractByRegex(html, FILENAME_INPUT_PATTERN);
            }
            
            // 提取文件大小：'filesize': 'xxx' 或 "filesize": "xxx"
            String fileSizeStr = extractByRegex(html, FILESIZE_PATTERN);
            Long fileSize = null;
            if (fileSizeStr != null) {
                try {
                    fileSize = Long.parseLong(fileSizeStr);
                } catch (NumberFormatException ignored) {}
            }
            
            // 提取文件类型/后缀：'suffix': 'xxx' 或 "suffix": "xxx"
            String suffix = extractByRegex(html, SUFFIX_PATTERN);
            
            // 提取objectId（文件ID）：'objectId': 'xxx' 或 "objectId": "xxx"
            String objectId = extractByRegex(html, OBJECT_ID_PATTERN);
            
            // 提取创建者：'creator': 'xxx' 或 "creator": "xxx"
            String creator = extractByRegex(html, CREATOR_PATTERN);
            
            // 提取上传时间：'uploadDate': timestamp
            String uploadDate = extractByRegex(html, UPLOAD_DATE_PATTERN);
            
            // 提取缩略图：'thumbnail': 'xxx' 或 "thumbnail": "xxx"
            String thumbnail = extractByRegex(html, THUMBNAIL_PATTERN);
            
            // 设置文件信息
            if (fileName != null) {
                fileInfo.setFileName(fileName);
            }
            
            if (fileSize != null) {
                fileInfo.setSize(fileSize);
                fileInfo.setSizeStr(FileSizeConverter.convertToReadableSize(fileSize));
            }
            
            if (suffix != null) {
                fileInfo.setFileType(suffix);
            }
            
            if (objectId != null) {
                fileInfo.setFileId(objectId);
            }
            
            if (creator != null) {
                fileInfo.setCreateBy(creator);
            }
            
            if (uploadDate != null) {
                try {
                    long timestamp = Long.parseLong(uploadDate);
                    // 转换为日期格式
                    java.time.Instant instant = java.time.Instant.ofEpochMilli(timestamp);
                    java.time.LocalDateTime dateTime = java.time.LocalDateTime.ofInstant(instant, 
                            java.time.ZoneId.systemDefault());
                    fileInfo.setCreateTime(dateTime.format(
                            java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
                } catch (NumberFormatException ignored) {}
            }
            
            if (thumbnail != null) {
                fileInfo.setPreviewUrl(thumbnail);
            }
            
            fileInfo.setPanType(shareLinkInfo.getType());
            
            // 将文件信息存储到shareLinkInfo的otherParam中
            shareLinkInfo.getOtherParam().put("fileInfo", fileInfo);
            
        } catch (Exception e) {
            log.warn("提取文件信息失败: {}", e.getMessage());
        }
    }
    
    /**
     * 使用正则表达式提取内容
     */
    private String extractByRegex(String text, Pattern pattern) {
        Matcher matcher = pattern.matcher(text);
        if (matcher.find()) {
            return matcher.group(1);
        }
        return null;
    }


//    public static void main(String[] args) {
//        String s = new PcxTool(ShareLinkInfo.newBuilder().shareUrl("https://pan-yz.cldisk.com/external/m/file/953658049102462976")
//                .shareKey("953658049102462976")
//                .build()).parseSync();
//        System.out.println(s);
//    }
}
