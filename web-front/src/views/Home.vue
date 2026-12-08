<template>
  <div id="app" v-cloak  :class="{ 'dark-theme': isDarkMode }">
    <!-- <el-dialog
      v-model="showRiskDialog"
      title="使用本网站您应该同意"
      width="300px"
      :close-on-click-modal="false"
      :close-on-press-escape="false"
      :show-close="false"
      center
    >
      <div style="font-size:1.08em;line-height:1.8;">
        请勿在本平台分享、传播任何违法内容，包括但不限于：<br>
        违规视频、游戏外挂、侵权资源、涉政涉黄等。<br>        
      </div>
      <template #footer>
        <el-button type="primary" @click="ackRisk">我知道了</el-button>
      </template>
    </el-dialog> -->
    <!-- 顶部反馈栏（小号、灰色、无红边框） -->
    <div class="feedback-bar">
      <a :href="githubRepoUrl + '/issues'" target="_blank" rel="noopener" class="feedback-link mini">
        <i class="fas fa-bug feedback-icon"></i>
        反馈
      </a>
      <a :href="githubRepoUrl" target="_blank" rel="noopener" class="feedback-link mini">
        <i class="fab fa-github feedback-icon"></i>
        源码
      </a>
      <a href="https://blog.qaiu.top" target="_blank" rel="noopener" class="feedback-link mini">
        <i class="fas fa-blog feedback-icon"></i>
        博客
      </a>
      <a href="https://blog.qaiu.top/archives/netdisk-fast-download-bao-ta-an-zhuang-jiao-cheng" target="_blank" rel="noopener" class="feedback-link mini">
        <i class="fas fa-server feedback-icon"></i>
        部署
      </a>
    </div>
    <el-row :gutter="20" style="margin-left: 0; margin-right: 0;">
      <el-card class="box-card">
        <div style="display: flex; justify-content: space-between; align-items: center;">
          <!-- 左侧：认证配置 + 捐赠账号 按钮组 -->
          <div style="display: flex; gap: 6px; align-items: center;">
            <el-tooltip content="配置临时认证信息" placement="bottom">
              <el-button 
                :type="hasAuthConfig ? 'primary' : 'default'" 
                :class="{ 'auth-config-btn-active': hasAuthConfig }"
                circle 
                size="small" 
                @click="showAuthConfigDialog = true">
                <el-icon><Key /></el-icon>
              </el-button>
            </el-tooltip>
            <el-tooltip v-if="donatedAccountsEnabled" content="捐赠网盘账号" placement="bottom">
              <el-button circle size="small" type="warning" @click="showDonateDialog = true">
                <el-icon><Present /></el-icon>
              </el-button>
            </el-tooltip>
          </div>
          <!-- 右侧：下载器 + 暗色模式 -->
          <div style="display: flex; gap: 8px; align-items: center;">
            <el-button link type="primary" @click="openAria2Dialog" style="position: relative;">
              <span :class="['aria2-status-dot', aria2Connected ? 'connected' : 'disconnected']"></span>
              {{ aria2Connected ? ('已连接 - ' + downloaderTypeName) : '下载器' }}
            </el-button>
            <DarkMode @theme-change="handleThemeChange" />
          </div>
        </div>
        <div class="demo-basic--circle">
          <div class="block" style="text-align: center;">
            <img :height="150" src="../../public/images/logo01.png" alt="lz">
          </div>
        </div>
        <!-- 项目简介移到卡片内 -->
        <div class="project-intro">
          <div class="intro-title">NFD网盘直链解析 {{ projectVersion }}</div>
          <div class="intro-desc">
            <div>支持网盘：蓝奏云、蓝奏云优享、小飞机盘、123云盘、夸克网盘、UC网盘、iCloud、移动云空间、联想乐云、QQ闪传等 <el-link style="color:#606cf5" :href="githubRepoUrl + '?tab=readme-ov-file#%E7%BD%91%E7%9B%98%E6%94%AF%E6%8C%81%E6%83%85%E5%86%B5'" target="_blank"> &gt;&gt; </el-link></div>
            <div>文件夹解析支持：蓝奏云、蓝奏云优享、小飞机盘、123云盘、夸克网盘、UC网盘</div>
          </div>
        </div>
        <div class="typo">
          <p>节点1: 回源请求数:{{ node1Info.parserTotal }}, 缓存请求数:{{ node1Info.cacheTotal }}, 总数:{{ node1Info.total }}</p>
        </div>
        
        <hr>
        
        <div class="main" v-loading="isLoading">
          <div class="grid-content">
            <!-- 开关按钮，控制是否自动读取剪切板 -->
            <el-switch v-model="autoReadClipboard" active-text="自动识别剪切板"></el-switch>

            <el-input placeholder="请粘贴分享链接(http://或https://)" v-model="link" id="url" @paste="onPaste" @blur="normalizeShortcutInput">
              <template #prepend>分享链接</template>
              <template #append v-if="!autoReadClipboard">
                <el-button @click="getPaste(true)">读取剪切板</el-button>
              </template>
            </el-input>
            
            <el-input placeholder="请输入密码" v-model="password" id="url">
              <template #prepend>分享密码</template>
            </el-input>
            
            <el-input v-show="directLink" :value="directLink" id="url">
              <template #prepend>智能直链</template>
              <template #append>
                <el-button v-clipboard:copy="directLink" v-clipboard:success="onCopy" v-clipboard:error="onError">
                  <el-icon><CopyDocument /></el-icon>
                </el-button>
              </template>
            </el-input>

            <p style="text-align: center">
              <el-button class="parse-action-btn" type="success" style="margin-left: 40px" @click="parseFile">解析文件</el-button>
              <el-button class="parse-action-btn" type="success" style="margin-left: 20px" @click="parseDirectory">解析目录</el-button>
              <el-button style="margin-left: 20px" @click="generateMarkdown">生成Markdown</el-button>
              <el-button style="margin-left: 20px" @click="generateQRCode">扫码下载</el-button>
              <el-button style="margin-left: 20px" @click="getStatistics">分享统计</el-button>

            </p>
          </div>

          <div v-if="streamDownloadBusy" class="stream-download-status">
            <div class="stream-download-status-row">
              <p role="status">{{ streamDownloadStatus }}</p>
              <el-button v-if="streamDownloadController" size="small" @click="streamDownloadController.abort()">
                暂停
              </el-button>
            </div>
            <el-progress v-if="streamDownloadController"
              aria-label="文件下载进度"
              :aria-hidden="streamDownloadTotal ? undefined : 'true'"
              :percentage="streamDownloadTotal ? streamDownloadPercent : 35"
              :indeterminate="!streamDownloadTotal"
              :show-text="!!streamDownloadTotal" />
          </div>

          <!-- 解析结果 -->
          <div v-if="parseResult.code" style="margin-top: 10px">
            <strong :style="parseResult.code === 200 ? 'color:var(--el-color-success)' : 'color:var(--el-color-danger)'">
              {{ parseResult.code === 200 ? '解析成功' : '解析失败' }}
            </strong>
            <span v-if="parseResult.code === 200 && parsedFileMeta.length" class="parse-file-meta">
              <el-tag v-for="item in parsedFileMeta" :key="item" size="small" type="info" effect="plain">{{ item }}</el-tag>
            </span>
            <json-viewer :value="parseResult" :expand-depth="5" copyable boxed sort />
            <!-- 下载链接卡片 -->
            <div v-if="downloadUrl" style="margin-top: 15px;">
              <el-card shadow="hover" class="download-result-card">
                <template #header>
                  <div style="display: flex; align-items: center; justify-content: space-between;">
                    <span>下载链接</span>
                    <div style="display: flex; gap: 8px;">
                      <el-tooltip :disabled="!needsDownloader"
                        content="该网盘需使用下载器下载" placement="top">
                        <el-button @click="openUrl(downloadUrl)" type="primary" size="small"
                          :disabled="needsDownloader">
                          <el-icon style="margin-right: 4px;"><Download /></el-icon> 下载
                        </el-button>
                      </el-tooltip>
                      <el-button v-if="canStreamDownload" size="small" :loading="streamDownloadBusy"
                        @click="handleStreamDownload">
                        流式保存 / 续传
                      </el-button>
                      <el-button @click="openUrl(getPreviewLink())" type="default" size="small"
                        :disabled="needsDownloader">
                        <el-icon style="margin-right: 4px;"><View /></el-icon> 预览
                      </el-button>
                      <el-tooltip :disabled="aria2Connected"
                        content="下载器未连接，请点击右上角「下载器」配置" placement="top">
                        <el-button
                          @click="handleAria2Download" :loading="aria2Downloading"
                          type="success" size="small" :disabled="!aria2Connected">
                          <el-icon style="margin-right: 4px;"><Download /></el-icon> 发送到下载器
                        </el-button>
                      </el-tooltip>
                    </div>
                  </div>
                </template>
                <el-input :value="downloadUrl" readonly>
                  <template #append>
                    <el-tooltip :disabled="!needsDownloader"
                      content="该网盘需使用下载器，无法直接复制直链" placement="top">
                      <el-button v-clipboard:copy="downloadUrl" v-clipboard:success="onCopy"
                        v-clipboard:error="onError" style="padding: 0 14px;"
                        :disabled="needsDownloader">
                        <el-icon><CopyDocument/></el-icon>
                      </el-button>
                    </el-tooltip>
                  </template>
                </el-input>
                <!-- 文件元信息 -->
                <div style="margin-top: 10px; font-size: 13px; color: var(--el-text-color-secondary);">
                  <span v-if="parseResult.data?.sizeStr" style="margin-right: 16px;">
                    大小: <strong>{{ parseResult.data.sizeStr }}</strong>
                  </span>
                  <span v-if="parseResult.data?.downloadShortUrl" style="margin-right: 16px;">
                    短链: <a :href="parseResult.data.downloadShortUrl" target="_blank" class="file-meta-link">{{ parseResult.data.downloadShortUrl }}</a>
                  </span>
                </div>
                <!-- 调试命令区（默认折叠） -->
                <div v-if="aria2Command || aria2JsonRpc || curlCommand" style="margin-top: 12px;">
                  <el-collapse v-model="activeDebugCommands">
                    <el-collapse-item name="debug">
                      <template #title>
                        <span style="font-size: 13px; color: var(--el-text-color-secondary);">命令行 / 调试参数</span>
                      </template>
                      <div v-if="aria2Command" class="debug-cmd-section">
                        <div class="debug-cmd-label">Aria2 下载命令</div>
                        <el-input :value="aria2Command" type="textarea" :rows="2" readonly />
                        <div style="text-align: right; margin-top: 6px;">
                          <el-button v-clipboard:copy="aria2Command" v-clipboard:success="onCopy"
                            v-clipboard:error="onError" size="small">
                            <el-icon><CopyDocument/></el-icon> 复制
                          </el-button>
                        </div>
                      </div>
                      <div v-if="aria2JsonRpc" class="debug-cmd-section">
                        <div class="debug-cmd-label">Aria2 JSON-RPC</div>
                        <el-input :value="aria2JsonRpc" type="textarea" :rows="2" readonly />
                        <div style="text-align: right; margin-top: 6px;">
                          <el-button v-clipboard:copy="aria2JsonRpc" v-clipboard:success="onCopy"
                            v-clipboard:error="onError" size="small">
                            <el-icon><CopyDocument/></el-icon> 复制
                          </el-button>
                        </div>
                      </div>
                      <div v-if="curlCommand" class="debug-cmd-section">
                        <div class="debug-cmd-label">curl 下载命令</div>
                        <el-input :value="curlCommand" type="textarea" :rows="2" readonly />
                        <div style="text-align: right; margin-top: 6px;">
                          <el-button v-clipboard:copy="curlCommand" v-clipboard:success="onCopy"
                            v-clipboard:error="onError" size="small">
                            <el-icon><CopyDocument/></el-icon> 复制
                          </el-button>
                        </div>
                      </div>
                    </el-collapse-item>
                  </el-collapse>
                </div>
              </el-card>
            </div>
          </div>
          <!-- 文件需要下载器弹窗 -->
          <DownloadDialog v-model:visible="downloadDialogVisible" :download-info="downloadDialogInfo" />

          <!-- Markdown链接 -->
          <div v-if="markdownText" style="text-align: center">
            <el-input :value="markdownText" readonly>
              <template #append>
                <el-button v-clipboard:copy="markdownText" v-clipboard:success="onCopy" v-clipboard:error="onError">
                  <el-icon><CopyDocument /></el-icon>
                </el-button>
              </template>
            </el-input>
          </div>

          <!-- 二维码 -->
          <div style="text-align: center" v-show="showQRCode">
            <canvas ref="qrcodeCanvas"></canvas>
            <div style="text-align: center">
              <el-link target="_blank" :href="qrCodeUrl">{{ qrCodeUrl }}</el-link>
            </div>
          </div>

          <!-- 统计信息 -->
          <div v-if="statisticsData.shareLinkInfo">
            <el-descriptions class="margin-top" title="分享详情" :column="1" border>
              <template slot="extra">
                <el-button type="primary" size="small">操作</el-button>
              </template>
              <el-descriptions-item label="网盘名称">{{ statisticsData.shareLinkInfo.panName }}</el-descriptions-item>
              <el-descriptions-item label="网盘标识">{{ statisticsData.shareLinkInfo.type }}</el-descriptions-item>
              <el-descriptions-item label="分享Key">{{ statisticsData.shareLinkInfo.shareKey }}</el-descriptions-item>
              <el-descriptions-item label="分享链接">
                <el-link target="_blank" :href="statisticsData.shareLinkInfo.shareUrl">{{ statisticsData.shareLinkInfo.shareUrl }}</el-link>
              </el-descriptions-item>
              <el-descriptions-item label="jsonApi链接">
                <el-link target="_blank" :href="statisticsData.apiLink">{{ statisticsData.apiLink }}</el-link>
              </el-descriptions-item>
              <el-descriptions-item label="302下载链接">
                <el-link target="_blank" :href="statisticsData.downLink">{{ statisticsData.downLink }}</el-link>
              </el-descriptions-item>
              <el-descriptions-item label="302预览链接">
                <el-link target="_blank" :href="statisticsData.viewLink">{{ statisticsData.viewLink }}</el-link>
              </el-descriptions-item>
              <el-descriptions-item label="解析次数">{{ statisticsData.parserTotal }}</el-descriptions-item>
              <el-descriptions-item label="缓存命中次数">{{ statisticsData.cacheHitTotal }}</el-descriptions-item>
              <el-descriptions-item label="总请求次数">{{ statisticsData.sumTotal }}</el-descriptions-item>
            </el-descriptions>
          </div>

          <!-- 错误徽章，解析失败时显示，可手动关闭，解析成功自动关闭 -->
          <transition name="el-fade-in">
            <div v-if="errorBadgeVisible"
              style="position:fixed;z-index:9999;top:80px;right:24px;display:flex;align-items:center;background:#fff1f0;border:1px solid #ffccc7;border-radius:16px;padding:6px 8px 6px 14px;box-shadow:0 2px 10px rgba(217,48,38,.12);cursor:pointer;"
              @click.self="errorDialogVisible=true">
              <i class="fas fa-exclamation-circle" style="color:#d93026;font-size:15px;margin-right:7px;pointer-events:none;"></i>
              <span style="font-size:14px;color:#d93026;margin-right:8px;pointer-events:none;" @click="errorDialogVisible=true">解析出错</span>
              <el-button
                size="small" circle
                style="width:20px;height:20px;min-height:20px;padding:0;background:transparent;border:none;color:#d93026;"
                @click.stop="errorBadgeVisible=false">
                <i class="el-icon-close" style="font-size:12px;"></i>
              </el-button>
            </div>
          </transition>

          <!-- 错误弹窗 -->
          <el-dialog v-model="errorDialogVisible" width="500px" :show-close="true" @close="errorMsgExpanded=false">
            <template #title>
              <i class="fas fa-exclamation-circle" style="color:#d93026;margin-right:8px;"></i>
              <span style="color:#d93026;font-weight:600;">解析出错</span>
            </template>
            <div style="font-size:13px;color:#606266;margin-bottom:12px;word-break:break-all;line-height:1.6;">
              <template v-if="errorDetail">
                <span>{{ errorMsgExpanded ? (errorDetail.msg || errorDetail.message) : truncateMsg(errorDetail.msg || errorDetail.message) }}</span>
                <a v-if="!errorMsgExpanded && (errorDetail.msg || errorDetail.message || '').length > 150"
                   href="#" style="color:#1677ff;margin-left:4px;"
                   @click.prevent="errorMsgExpanded=true">展开</a>
                <a v-if="errorMsgExpanded"
                   href="#" style="color:#1677ff;margin-left:4px;"
                   @click.prevent="errorMsgExpanded=false">收起</a>
              </template>
            </div>
            <template #footer>
              <el-button @click="errorDialogVisible = false">关闭</el-button>
              <el-button type="danger" plain @click="copyErrorDetails">
                <i class="fab fa-github" style="margin-right:6px;"></i>复制信息并前往 GitHub Issues
              </el-button>
            </template>
          </el-dialog>

          <!-- 临时认证配置弹窗 -->
          <el-dialog
              v-model="showAuthConfigDialog"
              title="临时认证配置"
              width="550px"
              :close-on-click-modal="false">
            <el-form :model="authConfig" label-width="100px" size="default">
              <el-form-item label="服务认证密钥">
                <el-input v-model="serverAuthKey" type="password" show-password
                          autocomplete="off" placeholder="自建站已配置的 authEncryptKey（仅本页内存）" />
              </el-form-item>
              <el-form-item label="网盘类型" required>
                <el-select v-model="authConfig.panType" placeholder="请选择网盘类型" style="width: 100%" @change="onPanTypeChange">
                  <el-option-group label="必须认证">
                    <el-option label="夸克网盘 (QK)" value="QK">
                      <span>夸克网盘 (QK)</span>
                      <el-tag size="small" type="danger" style="margin-left: 8px">必须</el-tag>
                    </el-option>
                    <el-option label="UC网盘 (UC)" value="UC">
                      <span>UC网盘 (UC)</span>
                      <el-tag size="small" type="danger" style="margin-left: 8px">必须</el-tag>
                    </el-option>
                  </el-option-group>
                  <el-option-group label="大文件需认证">
                    <el-option label="小飞机网盘 (FJ)" value="FJ">
                      <span>小飞机网盘 (FJ)</span>
                      <el-tag size="small" type="warning" style="margin-left: 8px">大文件</el-tag>
                    </el-option>
                    <el-option label="蓝奏优享 (IZ)" value="IZ">
                      <span>蓝奏优享 (IZ)</span>
                      <el-tag size="small" type="warning" style="margin-left: 8px">大文件</el-tag>
                    </el-option>
                    <el-option label="123云盘 (YE)" value="YE">
                      <span>123云盘 (YE)</span>
                      <el-tag size="small" type="warning" style="margin-left: 8px">部分分享需登录</el-tag>
                    </el-option>
                  </el-option-group>
                </el-select>
              </el-form-item>
              
              <el-form-item label="认证类型">
                <el-select v-model="authConfig.authType" placeholder="请选择认证类型" style="width: 100%">
                  <el-option 
                    v-for="opt in getSupportedAuthTypes()" 
                    :key="opt.value" 
                    :label="opt.label" 
                    :value="opt.value" />
                </el-select>
              </el-form-item>
              
              <el-form-item v-if="authConfig.authType === 'password'" label="用户名">
                <el-input v-model="authConfig.username" placeholder="请输入用户名" />
              </el-form-item>
              
              <el-form-item v-if="authConfig.authType === 'password'" label="密码">
                <el-input v-model="authConfig.password" type="password" show-password placeholder="请输入密码" />
              </el-form-item>
              
              <el-form-item v-if="authConfig.authType && authConfig.authType !== 'password'" label="Token/Cookie">
                <el-input 
                  v-model="authConfig.token" 
                  type="textarea" 
                  :rows="3" 
                  :placeholder="getTokenPlaceholder()" />
              </el-form-item>
              
              <el-form-item v-if="authConfig.authType === 'custom'" label="扩展字段1">
                <el-input v-model="authConfig.ext1" placeholder="格式: key:value" />
              </el-form-item>
              
              <el-form-item v-if="authConfig.authType === 'custom'" label="扩展字段2">
                <el-input v-model="authConfig.ext2" placeholder="格式: key:value" />
              </el-form-item>
              
              <el-alert 
                :type="getPanAuthAlertType()"
                :closable="false"
                show-icon
                style="margin-bottom: 15px;">
                <template #title>
                  <span>{{ getPanAuthHint() }}</span>
                </template>
              </el-alert>
              
              <!-- 已配置的网盘列表 -->
              <div v-if="Object.keys(allAuthConfigs).length > 0" style="margin-top: 10px;">
                <el-divider content-position="left">已配置的网盘</el-divider>
                <el-tag 
                  v-for="(config, panType) in allAuthConfigs" 
                  :key="panType"
                  closable
                  :type="panType === authConfig.panType ? 'primary' : 'info'"
                  style="margin-right: 8px; margin-bottom: 8px; cursor: pointer;"
                  @click="loadPanConfig(panType)"
                  @close="removePanConfig(panType)">
                  {{ getPanDisplayName(panType) }}
                </el-tag>
              </div>
            </el-form>
            
            <template #footer>
              <el-button @click="clearAuthConfig">
                <el-icon><Delete /></el-icon> 清除配置
              </el-button>
              <el-button @click="showAuthConfigDialog = false">取消</el-button>
              <el-button type="primary" @click="saveAuthConfig">
                <el-icon><Check /></el-icon> 保存
              </el-button>
            </template>
          </el-dialog>

          <!-- 目录树组件 -->
          <div v-if="showDirectoryTree" class="directory-tree-container">
            <div v-if="folderParseMeta.length" style="margin-bottom: 10px;">
              <strong style="color:var(--el-color-success)">解析成功</strong>
              <span class="parse-file-meta">
                <el-tag v-for="item in folderParseMeta" :key="item" size="small" type="info" effect="plain">{{ item }}</el-tag>
              </span>
            </div>
            <div style="margin-bottom: 10px; text-align: right;">
              <ViewModeSwitch v-model="directoryViewMode" pane-label="窗格" tree-label="文件树" />
            </div>
            <DirectoryTree 
              :file-list="directoryData" 
              :root-page-info="directoryPageInfo"
              :share-url="link"
              :password="password"
              :auth="directoryAuth"
              :view-mode="directoryViewMode"
              @file-click="handleFileClick"
            />
          </div>
        </div>
      </el-card>
    </el-row>

      <!-- 下载器设置 Dialog -->
      <el-dialog v-model="aria2DialogVisible" title="下载器设置" width="min(500px, 92vw)" :close-on-click-modal="false">
        <div class="aria2-config-section">
          <div class="aria2-config-title">
            <el-icon><Setting /></el-icon>
            <span>下载器类型</span>
          </div>
          <el-select v-model="aria2ConfigForm.downloaderType" style="width: 100%;" @change="onDownloaderTypeChange">
            <el-option label="Motrix (推荐)" value="motrix" />
            <el-option label="Gopeed" value="gopeed" />
            <el-option label="Aria2" value="aria2" />
            <el-option label="迅雷" value="thunder" />
          </el-select>
          <el-alert
            v-if="aria2ConfigForm.downloaderType !== 'thunder'"
            title="Motrix: 端口 16800 | Gopeed: 端口 9999 | Aria2: 端口 6800"
            type="info" :closable="false" show-icon style="margin-top: 8px;"
          />
          <el-alert
            v-else
            title="迅雷通过 JS-SDK 调用本地客户端，无需配置 RPC"
            type="info" :closable="false" show-icon style="margin-top: 8px;"
          />
          <div style="margin-top: 10px; font-size: 13px; color: var(--el-text-color-secondary);">
            没有下载器？
            <el-link type="primary" href="https://motrix.app" target="_blank" rel="noopener noreferrer">Motrix</el-link> /
            <el-link type="primary" href="https://github.com/GopeedLab/gopeed/releases" target="_blank" rel="noopener noreferrer">Gopeed</el-link> /
            <el-link type="primary" href="https://www.xunlei.com" target="_blank" rel="noopener noreferrer">迅雷</el-link>
          </div>
        </div>
        <div v-show="aria2ConfigForm.downloaderType !== 'thunder'" class="aria2-config-section">
          <div class="aria2-config-title"><el-icon><Monitor /></el-icon><span>RPC 地址</span></div>
          <el-input v-model="aria2ConfigForm.rpcUrl" placeholder="http://localhost:6800/jsonrpc" clearable />
        </div>
        <div v-show="aria2ConfigForm.downloaderType !== 'thunder'" class="aria2-config-section">
          <div class="aria2-config-title"><el-icon><Key /></el-icon><span>RPC 密钥 (可选)</span></div>
          <el-input v-model="aria2ConfigForm.rpcSecret" placeholder="如果设置了密钥请输入" show-password clearable autocomplete="new-password" />
        </div>
        <div class="aria2-config-section">
          <el-button link type="primary" @click="aria2ShowAdvanced = !aria2ShowAdvanced">
            {{ aria2ShowAdvanced ? '收起选项 ▲' : '更多选项 ▼' }}
          </el-button>
          <el-collapse-transition>
            <div v-show="aria2ShowAdvanced" style="margin-top: 10px;">
              <div class="aria2-config-title"><el-icon><Folder /></el-icon><span>下载目录</span></div>
              <el-input v-model="aria2ConfigForm.downloadDir" placeholder="留空使用默认下载目录" clearable />
            </div>
          </el-collapse-transition>
        </div>
        <div v-if="aria2Version && aria2ConfigForm.downloaderType !== 'thunder'" class="aria2-config-section" style="text-align: center;">
          <el-tag type="success" size="small">
            <el-icon style="vertical-align: middle;"><SuccessFilled /></el-icon>
            已连接 - {{ downloaderTypeName }} {{ aria2Version }}
          </el-tag>
        </div>
        <div v-if="aria2ConfigForm.downloaderType === 'thunder'" class="aria2-config-section" style="text-align: center;">
          <el-tag type="info" size="small">迅雷通过浏览器唤起本地客户端，无需测试连接</el-tag>
        </div>
        <div v-show="aria2ConfigForm.downloaderType !== 'thunder'" class="aria2-config-section" style="display: flex; gap: 12px; justify-content: center; flex-wrap: wrap;">
          <el-button :loading="aria2Testing" @click="testAria2Connection(false)" type="primary" plain>
            <el-icon><Download /></el-icon> 测试连接
          </el-button>
          <el-button :loading="aria2AutoDetecting" @click="autoDetectDownloader" type="success" plain>
            <el-icon><Search /></el-icon> 自动检测
          </el-button>
        </div>
        <div style="text-align: center; margin-top: 12px;">
          <el-button type="primary" @click="saveAria2Config" style="min-width: 180px;">
            <el-icon><Select /></el-icon> 保存设置
          </el-button>
        </div>
      </el-dialog>
    
    <!-- 版本号显示 -->
    <div class="version-info">
      <span class="version-text">内部版本: {{ buildVersion }}</span>
      <el-link v-if="playgroundEnabled" :href="'/playground'" class="playground-link">脚本演练场</el-link>
    </div>
    
    <!-- 捐赠账号弹窗 -->
    <el-dialog
        v-model="showDonateDialog"
        title="🎁 捐赠网盘账号"
        width="550px"
        :close-on-click-modal="false"
        @open="loadDonateAccountCounts">
      <el-alert type="info" :closable="false" show-icon style="margin-bottom: 15px;">
        <template #title>
          捐赠您的网盘 Cookie/Token，解析时将从所有捐赠账号中随机选择使用，分摊请求压力。
        </template>
      </el-alert>
      
      <!-- 已捐赠账号数量统计 -->
      <div v-if="donateAccountCounts.active.total + donateAccountCounts.inactive.total > 0" style="margin-bottom: 16px;">
        <el-divider content-position="left">
          当前账号池（活跃 {{ donateAccountCounts.active.total }} / 失效 {{ donateAccountCounts.inactive.total }}）
        </el-divider>

        <div style="margin-bottom: 8px;">
          <el-tag type="success" style="margin-right: 8px;">活跃账号</el-tag>
          <el-tag
            v-for="(count, panType) in donateAccountCounts.active"
            :key="`active-${panType}`"
            v-show="panType !== 'total'"
            type="success"
            style="margin-right: 6px; margin-bottom: 4px;">
            {{ getPanDisplayName(panType) }}: {{ count }} 个
          </el-tag>
        </div>

        <div>
          <el-tag type="danger" style="margin-right: 8px;">失效账号</el-tag>
          <el-tag
            v-for="(count, panType) in donateAccountCounts.inactive"
            :key="`inactive-${panType}`"
            v-show="panType !== 'total'"
            type="danger"
            style="margin-right: 6px; margin-bottom: 4px;">
            {{ getPanDisplayName(panType) }}: {{ count }} 个
          </el-tag>
        </div>
      </div>
      <div v-else style="margin-bottom: 16px; text-align: center; color: #999;">
        暂无捐赠账号，成为第一个捐赠者吧！
      </div>
      
      <el-form :model="donateConfig" label-width="100px" size="default">
        <el-form-item label="网盘类型" required>
          <el-select v-model="donateConfig.panType" placeholder="请选择网盘类型" style="width: 100%" @change="onDonatePanTypeChange">
            <el-option-group label="大文件需认证">
              <el-option label="小飞机网盘 (FJ)" value="FJ" />
              <el-option label="蓝奏优享 (IZ)" value="IZ" />
              <el-option label="123云盘 (YE)" value="YE" />
            </el-option-group>
          </el-select>
        </el-form-item>
        <el-form-item label="认证类型">
          <el-select v-model="donateConfig.authType" placeholder="请选择认证类型" style="width: 100%">
            <el-option 
              v-for="opt in getDonateAuthTypes()" 
              :key="opt.value" 
              :label="opt.label" 
              :value="opt.value" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="donateConfig.authType === 'password'" label="用户名">
          <el-input v-model="donateConfig.username" placeholder="请输入用户名" />
        </el-form-item>
        <el-form-item v-if="donateConfig.authType === 'password'" label="密码">
          <el-input v-model="donateConfig.password" type="password" show-password placeholder="请输入密码" />
        </el-form-item>
        <el-form-item v-if="donateConfig.authType && donateConfig.authType !== 'password'" label="Token/Cookie">
          <el-input 
            v-model="donateConfig.token" 
            type="textarea" 
            :rows="3" 
            placeholder="粘贴 Cookie 或 Token（从浏览器开发者工具获取）" />
        </el-form-item>
        <el-form-item label="备注（可选）">
          <el-input v-model="donateConfig.remark" placeholder="如：我的夸克小号" />
        </el-form-item>
      </el-form>
      
      <template #footer>
        <el-button @click="showDonateDialog = false">关闭</el-button>
        <el-button type="primary" @click="submitDonateAccount" :loading="donateSubmitting">
          <el-icon><Plus /></el-icon> 捐赠此账号
        </el-button>
      </template>
    </el-dialog>

  </div>

</template>

<script>
import axios from 'axios'
import QRCode from 'qrcode'
import DarkMode from '@/components/DarkMode'
import DirectoryTree from '@/components/DirectoryTree'
import ViewModeSwitch from '@/components/ViewModeSwitch'
import DownloadDialog from '@/components/DownloadDialog'
import parserUrl from '../parserUrl1'
import { openNoReferrer } from '../utils/openNoReferrer'
import { saveDownloadStream } from '../utils/streamDownload'
import parseResultMeta from '../utils/parseResultMeta'
import fileTypeUtils from '@/utils/fileTypeUtils'
import { ElMessage, ElMessageBox } from 'element-plus'
import { playgroundApi } from '@/utils/playgroundApi'
import { testConnection, autoDetect, addDownload, getConfig, saveConfig } from '@/utils/downloaderService'
import { PREVIEW_BASE_URL } from '@/utils/constants'

export default {
  name: 'Home',
  components: { DarkMode, DirectoryTree, ViewModeSwitch, DownloadDialog },
  mixins: [fileTypeUtils],
  data() {
    return {
      baseAPI: `${location.protocol}//${location.host}`,
      autoReadClipboard: true,
      isDarkMode: false,
      isLoading: false,
      errorBadgeVisible: false,
      errorMsgExpanded: false,

      // 输入数据
      link: "",
      password: "",
      
      // 解析结果
      parseResult: {},
      downloadUrl: null,
      directLink: '',
      previewBaseUrl: PREVIEW_BASE_URL,
      
      // 功能结果
      markdownText: '',
      showQRCode: false,
      qrCodeUrl: '',
      statisticsData: {},
      
      // 目录树
      showDirectoryTree: false,
      directoryData: [],
      directoryPageInfo: null,
      directoryAuth: '', // 目录解析时的加密 auth，透传给子目录/下载
      
      // 统计信息
      node1Info: {},
      node2Info: {},
      hasWarnedNoLink: false,
      directoryViewMode: 'pane', // 新增，目录树展示模式
      hasClipboardSuccessTip: false, // 新增，聚焦期间只提示一次
      showRiskDialog: false,
      baseUrl: location.origin,
      showListLink: '',

      errorDialogVisible: false,
      errorDetail: null,
      errorButtonVisible: false,
      
      // 版本信息
      buildVersion: '',
      
      // 演练场启用状态
      playgroundEnabled: false,
      
      // 临时认证配置
      showAuthConfigDialog: false,
      authConfig: {
        panType: '',     // 网盘类型: QK, UC, FJ, IZ
        authType: 'cookie',
        username: '',
        password: '',
        token: '',
        cookie: '',
        auth: '',
        ext1: '',
        ext2: '',
        ext3: '',
        ext4: '',
        ext5: ''
      },
      // 所有网盘的认证配置 { panType: config }
      allAuthConfigs: {},
      serverAuthKey: '',
      
      // 捐赠账号相关
      donatedAccountsEnabled: false,
      showDonateDialog: false,
      donateSubmitting: false,
      donateConfig: {
        panType: '',
        authType: 'cookie',
        username: '',
        password: '',
        token: '',
        remark: ''
      },
      // 捐赠账号数量统计
      donateAccountCounts: {
        active: { total: 0 },
        inactive: { total: 0 }
      },
      
      // 下载器相关
      aria2Connected: false,
      aria2Version: '',
      aria2DialogVisible: false,
      aria2ShowAdvanced: false,
      aria2Testing: false,
      aria2AutoDetecting: false,
      aria2Downloading: false,
      streamDownloadBusy: false,
      streamDownloadController: null,
      streamDownloadStatus: '',
      streamDownloadTotal: 0,
      streamDownloadPercent: 0,
      aria2ConfigForm: {
        downloaderType: 'aria2',
        rpcUrl: 'http://localhost:6800/jsonrpc',
        rpcSecret: '',
        downloadDir: ''
      },
      // 下载命令
      aria2Command: '',
      aria2JsonRpc: '',
      curlCommand: '',
      activeDebugCommands: [],
      // 下载器特殊头对话框
      downloadDialogVisible: false,
      downloadDialogInfo: null,
      // 目录解析支持的网盘列表
      directoryParseSupportedPans: [],
      // 后端支持网盘列表（用于短格式 type:key@pwd 展开）
      panList: []
    }
  },
  computed: {
    githubRepoUrl() {
      return process.env.VUE_APP_GITHUB_REPO_URL
    },
    projectVersion() {
      return process.env.VUE_APP_VERSION || '0.0.0'
    },
    parsedFileMeta() {
      const data = this.parseResult?.data || {}
      const info = data.fileInfo || data.otherParam?.fileInfo || {}
      const panType = info.panType || data.panType || ''
      return parseResultMeta.buildParseFileMeta({
        fileName: info.fileName,
        size: info.size,
        sizeStr: info.sizeStr,
        panType,
        panList: this.panList
      })
    },
    folderParseMeta() {
      if (!this.showDirectoryTree) return []
      const meta = [`${this.directoryData.length}${this.directoryPageInfo?.hasMore ? '+' : ''} 个文件/文件夹`]
      const recognized = parserUrl.parseLink(this.link || '')
      const panType = this.getCurrentPanType()
      const name = recognized?.name || (panType ? parseResultMeta.panDisplayName(panType.toLowerCase(), this.panList) : '')
      if (name) meta.push(name)
      return meta
    },
    // 检查是否配置了认证信息（针对当前链接的网盘类型）
    hasAuthConfig() {
      const panType = this.getCurrentPanType()
      if (!panType) return false
      return !!this.allAuthConfigs[panType]
    },
    // 获取已配置认证的网盘数量
    authConfigCount() {
      return Object.keys(this.allAuthConfigs).length
    },
    // 下载器类型名称
    downloaderTypeName() {
      const map = {
        motrix: 'Motrix',
        gopeed: 'Gopeed',
        aria2: 'Aria2',
        thunder: '迅雷'
      }
      return map[this.aria2ConfigForm.downloaderType] || 'Aria2'
    },
    canStreamDownload() {
      return typeof window.showSaveFilePicker === 'function' && /^https?:\/\//i.test(this.downloadUrl || '') &&
        !this.needsDownloader && !/^https:\/\/pan-yz\.(?:chaoxing\.com|cldisk\.com)\//i.test(this.link || '') &&
        this.parseResult?.data?.fileInfo?.panType !== 'pcx'
    },
    // 带 Cookie 的直链浏览器带不上，仍走下载器。
    // 夸克 / UC 的公开 H5 文件地址没有 Cookie，允许浏览器打开；文件名在 URL 的 filename 上
    // （跨域时 a[download] 无效，不能靠它改名）。
    needsDownloader() {
      const data = this.parseResult?.data
      const pan = (this.getCurrentPanType() || '').toLowerCase()
      const headers = data && (data.downloadHeaders || data.otherParam?.downloadHeaders)
      const hasCookie = !!(headers && (headers.cookie || headers.Cookie))
      if (pan === 'uc' || pan === 'qk') {
        if (!data) return true
        if (hasCookie) return true
        return !!(data.needDownloader || data.otherParam?.needDownloader)
      }
      if (!data) return false
      if (data.needDownloader || data.otherParam?.needDownloader) return true
      return hasCookie
    }
  },
  methods: {
    // 从分享链接中提取网盘类型
    getCurrentPanType() {
      if (!this.link) return ''
      const url = this.link.toLowerCase()
      if (url.includes('quark.cn') || url.includes('pan.quark.cn')) return 'QK'
      if (url.includes('drive.uc.cn') || url.includes('fast.uc.cn')) return 'UC'
      if (url.includes('feijipan.com') || url.includes('feijihe.com') || url.includes('xiaofeiyang.com')) return 'FJ'
      if (url.includes('ilanzou.com') || url.includes('lanzouv.com')) return 'IZ'
      // 123网盘域名较多（如 123pan.com/123pan.cn/share.123pan.cn/123684.com/123865.com 等数字域名），使用规则匹配代替枚举
      if (/123\d{3}\.com|123panpay\.com|123pan\.(?:com|cn)/.test(url)) return 'YE'
      return ''
    },
    
    // 获取网盘显示名称
    getPanDisplayName(panType) {
      const names = {
        'QK': '夸克网盘',
        'UC': 'UC网盘',
        'FJ': '小飞机网盘',
        'IZ': '蓝奏优享',
        'YE': '123云盘'
      }
      return names[panType] || panType
    },
    
    // 获取认证提示信息
    getPanAuthHint() {
      const hints = {
        'QK': '夸克网盘必须配置 Cookie 才能解析和下载（登录后从浏览器开发者工具获取）',
        'UC': 'UC网盘必须配置 Cookie 才能解析和下载（登录后从浏览器开发者工具获取）',
        'FJ': '小飞机网盘大文件（>100MB）需要配置认证信息',
        'IZ': '蓝奏优享大文件需要配置认证信息',
        'YE': '123云盘部分分享（需要登录才能查看/下载）需要配置账号密码或 Authorization Token'
      }
      return hints[this.authConfig.panType] || '请选择网盘类型后配置认证信息'
    },
    
    // 获取提示类型
    getPanAuthAlertType() {
      if (!this.authConfig.panType) return 'info'
      if (this.authConfig.panType === 'QK' || this.authConfig.panType === 'UC') return 'warning'
      return 'info'
    },
    
    // 根据网盘类型获取支持的认证方式列表
    getSupportedAuthTypes() {
      const panType = this.authConfig.panType?.toLowerCase() || ''
      
      // 定义所有认证类型
      const allAuthTypes = {
        cookie: { label: 'Cookie', value: 'cookie' },
        accesstoken: { label: 'AccessToken', value: 'accesstoken' },
        authorization: { label: 'Authorization', value: 'authorization' },
        password: { label: '用户名密码', value: 'password' },
        custom: { label: '自定义', value: 'custom' }
      }
      
      // 根据网盘类型返回支持的认证方式
      switch (panType) {
        case 'qk':  // 夸克网盘：只支持Cookie
        case 'uc':  // UC网盘：只支持Cookie
        case 'qqwy': // QQ微云：只支持Cookie
        case 'pali': // 阿里云盘：只支持Cookie
          return [allAuthTypes.cookie]
          
        case 'fj':  // 小飞机网盘：只支持用户名密码
        case 'iz':  // 蓝奏优享：只支持用户名密码
          return [allAuthTypes.password]
          
        case 'ye':  // 123网盘：支持用户名密码和Authorization
          return [allAuthTypes.password, allAuthTypes.authorization]
          
        case 'p189': // 天翼云盘：支持用户名密码、AccessToken、Cookie
          return [allAuthTypes.password, allAuthTypes.accesstoken, allAuthTypes.cookie]
          
        case 'p139': // 移动云盘：支持Authorization
          return [allAuthTypes.authorization]
          
        case 'pwo':  // 联通云盘：支持AccessToken
          return [allAuthTypes.accesstoken]
          
        default:
          // 默认显示所有选项
          return Object.values(allAuthTypes)
      }
    },
    
    // 网盘类型变更时加载对应配置
    onPanTypeChange(panType) {
      // 先临时设置panType以便获取支持的认证类型
      const tempAuthConfig = { ...this.authConfig, panType }
      this.authConfig = tempAuthConfig
      
      // 获取该网盘支持的认证类型
      const supportedTypes = this.getSupportedAuthTypes()
      const defaultAuthType = supportedTypes.length > 0 ? supportedTypes[0].value : 'cookie'
      
      if (this.allAuthConfigs[panType]) {
        // 加载已有配置
        const config = this.allAuthConfigs[panType]
        this.authConfig = { ...this.authConfig, ...config, panType }
        // 确保认证类型在支持列表中
        if (!supportedTypes.find(t => t.value === this.authConfig.authType)) {
          this.authConfig.authType = defaultAuthType
        }
      } else {
        // 重置为默认值，使用该网盘默认的认证类型
        this.authConfig = {
          panType,
          authType: defaultAuthType,
          username: '',
          password: '',
          token: '',
          cookie: '',
          auth: '',
          ext1: '',
          ext2: '',
          ext3: '',
          ext4: '',
          ext5: ''
        }
      }
    },
    
    // 加载指定网盘的配置
    loadPanConfig(panType) {
      this.authConfig.panType = panType
      this.onPanTypeChange(panType)
    },
    
    // 删除指定网盘的配置
    removePanConfig(panType) {
      delete this.allAuthConfigs[panType]
      localStorage.setItem('nfd_auth_configs', JSON.stringify(this.allAuthConfigs))
      if (this.authConfig.panType === panType) {
        this.authConfig.panType = ''
      }
      this.$message.success(`已删除 ${this.getPanDisplayName(panType)} 的认证配置`)
      this.updateDirectLink()
    },
    
    // 获取 Token 输入框的提示文本
    getTokenPlaceholder() {
      const placeholders = {
        'accesstoken': '请输入 AccessToken',
        'cookie': '请输入 Cookie，例如: __puus=xxx; __pus=xxx（从浏览器开发者工具获取）',
        'authorization': '请输入 Authorization 头内容，例如: Bearer xxx',
        'custom': '请输入主 Token'
      }
      return placeholders[this.authConfig.authType] || '请输入认证信息'
    },
    
    // 保存认证配置
    saveAuthConfig() {
      if (![16, 24, 32].includes(new TextEncoder().encode(this.serverAuthKey).length)) {
        this.$message.warning('个人认证需要自建站配置的服务认证密钥（16、24 或 32 个 UTF-8 字节）')
        return
      }
      if (!this.authConfig.panType) {
        this.$message.warning('请先选择网盘类型')
        return
      }
      if (!this.authConfig.authType) {
        this.$message.warning('请选择认证类型')
        return
      }
      if (!this.authConfig.token && !this.authConfig.username) {
        this.$message.warning('请填写认证信息')
        return
      }
      
      // 保存到配置集合
      const configToSave = { ...this.authConfig }
      this.allAuthConfigs[this.authConfig.panType] = configToSave
      
      // 持久化到 localStorage
      localStorage.setItem('nfd_auth_configs', JSON.stringify(this.allAuthConfigs))
      this.showAuthConfigDialog = false
      this.$message.success(`${this.getPanDisplayName(this.authConfig.panType)} 认证配置已保存`)
      // 更新智能直链
      this.updateDirectLink()
    },
    
    // 清除所有认证配置
    clearAuthConfig() {
      this.authConfig = {
        panType: '',
        authType: 'cookie',
        username: '',
        password: '',
        token: '',
        cookie: '',
        auth: '',
        ext1: '',
        ext2: '',
        ext3: '',
        ext4: '',
        ext5: ''
      }
      this.allAuthConfigs = {}
      this.serverAuthKey = ''
      localStorage.removeItem('nfd_auth_configs')
      this.$message.success('所有认证配置已清除')
      this.showAuthConfigDialog = false
      // 更新智能直链
      this.updateDirectLink()
    },
    
    // 加载认证配置
    loadAuthConfig() {
      const saved = localStorage.getItem('nfd_auth_configs')
      if (saved) {
        try {
          this.allAuthConfigs = JSON.parse(saved)
        } catch (e) {
          console.error('加载认证配置失败:', e)
        }
      }
    },
    
    // 个人认证由可信客户端使用自建服务显式配置的密钥编码；捐赠凭据只在服务端使用。
    async generateAuthParam() {
      const panType = this.getCurrentPanType()
      if (!panType) return ''
      const config = this.allAuthConfigs[panType]
      if (!config) return ''
      const key = this.serverAuthKey
      if (![16, 24, 32].includes(new TextEncoder().encode(key).length)) return ''

      const authObj = {}
      if (config.authType) authObj.authType = config.authType
      if (config.username) authObj.username = config.username
      if (config.password) authObj.password = config.password
      if (config.token) authObj.token = config.token
      if (config.cookie) authObj.cookie = config.cookie
      if (config.auth) authObj.auth = config.auth
      if (config.ext1) authObj.ext1 = config.ext1
      if (config.ext2) authObj.ext2 = config.ext2
      if (config.ext3) authObj.ext3 = config.ext3
      if (config.ext4) authObj.ext4 = config.ext4
      if (config.ext5) authObj.ext5 = config.ext5

      try {
        const encrypted = this.aesEncrypt(JSON.stringify(authObj), key)
        return encodeURIComponent(encrypted)
      } catch (e) {
        console.error('生成认证参数失败:', e)
        return ''
      }
    },
    
    // AES 加密 (ECB 模式, PKCS5Padding)
    aesEncrypt(text, key) {
      // 使用 CryptoJS 进行 AES 加密
      const CryptoJS = require('crypto-js')
      const keyBytes = CryptoJS.enc.Utf8.parse(key)
      const encrypted = CryptoJS.AES.encrypt(text, keyBytes, {
        mode: CryptoJS.mode.ECB,
        padding: CryptoJS.pad.Pkcs7
      })
      return encrypted.toString() // Base64 编码
    },
    
    // 更新智能直链
    async updateDirectLink() {
      if (this.link) {
        const authParam = await this.generateAuthParam()
        const authSuffix = authParam ? `&auth=${authParam}` : ''
        this.directLink = `${this.baseAPI}/parser?url=${this.link}${this.password ? `&pwd=${this.password}` : ''}${authSuffix}`
      }
    },

    // 生成预览链接（WPS 云文档特殊处理）
    getPreviewLink() {
      // 判断 shareKey 是否以 pwps: 开头（WPS 云文档）
      const shareKey = this.parseResult?.data?.shareKey
      if (shareKey && shareKey.startsWith('pwps:')) {
        // WPS 云文档直接使用原始分享链接
        return this.link
      }
      // 其他类型使用默认预览服务
      return this.previewBaseUrl + encodeURIComponent(this.downloadUrl)
    },
    
    // 主题切换
    handleThemeChange(isDark) {
      this.isDarkMode = isDark
      if (document.body && document.body.classList) {
        document.body.classList.toggle('dark-theme', isDark)
      }
      window.localStorage.setItem('isDarkMode', isDark)

    },

    // 验证输入
    validateInput() {
      this.normalizeShortcutInput()
      this.clearResults()
      
      if (!this.link.startsWith("https://") && !this.link.startsWith("http://")) {
        this.$message.error("请输入有效链接!")
        throw new Error('请输入有效链接')
      }
    },

    // 获取后端支持网盘列表
    async getPanList() {
      try {
        const response = await axios.get(`${this.baseAPI}/v2/getPanList`)
        const payload = response?.data
        const list = Array.isArray(payload)
          ? payload
          : (Array.isArray(payload?.data) ? payload.data : [])
        if (list.length > 0) {
          this.panList = list
        }
      } catch (error) {
        // 静默失败：短格式解析会自动回退
      }
    },

    // 按后端网盘列表展开短格式（type:key@pwd）
    expandShortFormat(text) {
      const raw = (text || '').trim()
      if (!raw) return null

      const shortMatch = raw.match(/^([a-zA-Z][a-zA-Z0-9]{1,10}):([^@]+?)(?:@(.+))?$/)
      if (!shortMatch) return null

      const [, shortType, shortKey, shortPwd] = shortMatch
      const pan = this.panList.find(p => (p.type || '').toLowerCase() === shortType.toLowerCase())
      if (!pan || !pan.shareUrlFormat) return null

      const link = pan.shareUrlFormat
        .replace('{shareKey}', shortKey)
        .replace(/\{pwd}/g, shortPwd || '')

      return {
        link,
        pwd: shortPwd || '',
        name: pan.name || pan.type || shortType
      }
    },

    // 识别并转换短链输入（如 lz:shareKey@pwd），或从文本中提取链接
    normalizeShortcutInput() {
      if (!this.link) return
      const trimmed = this.link.trim()
      if (!trimmed) {
        this.link = ''
        return
      }
      this.link = trimmed

      // 已经是直接链接：仍尝试从整段文本中抽出标准分享地址
      if (trimmed.startsWith('http://') || trimmed.startsWith('https://')) {
        const linkInfo = parserUrl.parseLink(trimmed)
        if (linkInfo.link) {
          this.link = linkInfo.link
          const pwd = parserUrl.parsePwd(trimmed)
          if (!this.password && pwd) {
            this.password = pwd
          }
        }
        return
      }

      // 尝试短格式
      const shortInfo = this.expandShortFormat(trimmed)
      if (shortInfo) {
        this.link = shortInfo.link
        if (!this.password && shortInfo.pwd) {
          this.password = shortInfo.pwd
        }
        this.$message.success(`已识别短格式并自动转换，网盘类型: ${shortInfo.name}`)
        this.updateDirectLink()
        return
      }

      // 从文本中自动提取链接
      const linkInfo = parserUrl.parseLink(trimmed)
      if (linkInfo.link) {
        this.link = linkInfo.link
        const pwd = parserUrl.parsePwd(trimmed)
        if (!this.password && pwd) {
          this.password = pwd
        }
        this.$message.success(`已从文本中识别到 ${linkInfo.name} 分享链接`)
        this.updateDirectLink()
      }
    },

    // 粘贴事件：从粘贴的文本中自动提取链接
    onPaste(e) {
      this.$nextTick(() => {
        this.normalizeShortcutInput()
      })
    },

    // 清除结果
    clearResults() {
      this.parseResult = {}
      this.downloadUrl = null
      this.markdownText = ''
      this.showQRCode = false
      this.statisticsData = {}
      this.showDirectoryTree = false
      this.directoryData = []
      this.directoryPageInfo = null
      this.directoryAuth = ''
    },

    // 统一API调用（自动添加认证参数）
    async callAPI(endpoint, params = {}) {
      this.errorButtonVisible = false
      this.errorBadgeVisible = false
      try {
        this.isLoading = true
        // 添加认证参数（已有则不覆盖，便于目录树透传同一份 auth）
        if (!params.auth) {
          const authParam = await this.generateAuthParam()
          if (authParam) {
            params.auth = authParam
          }
        }
        const response = await axios.get(`${this.baseAPI}${endpoint}`, { params })

        if (response.data.code === 200) {
          // this.$message.success(response.data.msg || '操作成功')
          this.errorBadgeVisible = false
          return response.data
        } else {
          // 解析失败，显示徽章和弹窗
          this.errorDetail = response?.data
          this.errorButtonVisible = true
          this.errorBadgeVisible = true
          this.errorDialogVisible = true
          throw new Error(response.data.msg || '操作失败')
        }
      } catch (error) {
        // HTTP 非2xx时，从响应体中提取后端返回的错误信息
        if (error.response?.data?.msg) {
          this.errorDetail = error.response.data
          this.errorButtonVisible = true
          this.errorBadgeVisible = true
          this.errorDialogVisible = true
          this.$message.error(error.response.data.msg)
          throw new Error(error.response.data.msg)
        }
        this.errorBadgeVisible = true
        this.errorDialogVisible = true
        this.$message.error(error.message || '网络错误')
        throw error
      } finally {
        this.isLoading = false
      }
    },

    // 文件解析
    async parseFile() {
      try {
        this.validateInput()
        
        // 先调用 linkInfo 获取网盘类型
        const linkInfoResult = await this.callAPI('/v2/linkInfo', { 
          url: this.link,
          ...(this.password && { pwd: this.password })
        })
        
        const panType = linkInfoResult.data?.shareLinkInfo?.type
        const panName = linkInfoResult.data?.shareLinkInfo?.panName || '未知网盘'
        
        // 根据网盘类型给出提示
        if (panType === 'qk' || panType === 'uc') {
          // UC和夸克：提示使用命令行下载
          this.$message.warning({
            message: `${panName}无法在网页端直接下载，请点击"生成下载命令"按钮，使用命令行工具下载`,
            duration: 5000,
            showClose: true
          })
        } else if (panType === 'fj' || panType === 'lz' || panType === 'iz' || panType === 'le' || panType === 'ye') {
          // 小飞机、蓝奏、优享、联想乐云、123云盘：提示大文件/需登录分享需要认证
          const hasAuth = this.allAuthConfigs[panType]?.cookie || 
                          this.allAuthConfigs[panType]?.username ||
                          this.allAuthConfigs[panType]?.token ||
                          (this.donateAccountCounts.active[panType.toUpperCase()] || 0) > 0
          if (!hasAuth) {
            this.$message.info({
              message: `${panName}的大文件解析需要配置认证信息，请在"配置认证"中添加`,
              duration: 4000,
              showClose: true
            })
          }
        }
        
        // 继续解析文件
        const params = { url: this.link }
        if (this.password) params.pwd = this.password
        
        const result = await this.callAPI('/json/parser', params)
        this.parseResult = result
        this.downloadUrl = result.data?.directLink
        // 提取命令行参数
        const otherParam = result.data?.otherParam || {}
        this.aria2Command = otherParam.aria2Command || ''
        this.aria2JsonRpc = otherParam.aria2JsonRpc || ''
        this.curlCommand = otherParam.curlCommand || ''
        this.activeDebugCommands = []
        // 更新智能直链（包含认证参数）
        this.updateDirectLink()
        // 如果需要下载器（含特殊头），弹出下载器对话框
        const needDownloader = !!(result.data?.needDownloader || otherParam.needDownloader
          || otherParam.downloadHeaders?.cookie || otherParam.downloadHeaders?.Cookie)
        if (needDownloader) {
          this.downloadDialogInfo = {
            downloadUrl: result.data.directLink,
            fileName: result.data.fileInfo?.fileName || result.data.fileName || '',
            downloadHeaders: result.data.downloadHeaders || otherParam.downloadHeaders || {},
            aria2Command: this.aria2Command,
            curlCommand: this.curlCommand,
            aria2JsonRpc: this.aria2JsonRpc,
            needDownloader: true
          }
          this.downloadDialogVisible = true
        }
        this.$message.success('文件解析成功！')
      } catch (error) {
        console.error('文件解析失败:', error)
      }
    },

    // 目录解析
    async parseDirectory() {
      try {
        this.validateInput()
        const params = { url: this.link }
        if (this.password) params.pwd = this.password
        // 预先生成 auth，既给本次请求用，也透传给 DirectoryTree 子目录/下载
        this.directoryAuth = await this.generateAuthParam()
        if (this.directoryAuth) {
          params.auth = this.directoryAuth
        }
        
        // 直接调用 getFileListPage，让后端返回错误（不做客户端类型检查）
        const directoryResult = await this.callAPI('/v2/getFileListPage', params)
        const page = directoryResult.data || {}
        this.directoryPageInfo = Array.isArray(page) ? null : page
        this.directoryData = Array.isArray(page) ? page : (page.list || [])
        this.showDirectoryTree = true
        // 自动赋值分享链接
        this.showListLink = `${this.baseUrl}/showList?url=${encodeURIComponent(this.link)}`

        const more = this.directoryPageInfo?.hasMore ? '（当前为第 1 页，可在列表底部加载更多）' : ''
        this.$message.success(`目录解析成功！共找到 ${this.directoryData.length} 个文件/文件夹${more}`)
      } catch (error) {
        console.error('目录解析失败:', error)
      }
    },

    // 生成Markdown
    async generateMarkdown() {
      try {
        this.validateInput()
        const params = { url: this.link }
        if (this.password) params.pwd = this.password
        
        const result = await this.callAPI('/v2/linkInfo', params)
        this.markdownText = this.buildMarkdown('快速下载地址', result.data.downLink)
        this.$message.success('Markdown生成成功！')
      } catch (error) {
        console.error('生成Markdown失败:', error)
      }
    },

    // 生成二维码
    async generateQRCode() {
      try {
        this.validateInput()
        const params = { url: this.link }
        if (this.password) params.pwd = this.password
        
        const result = await this.callAPI('/v2/linkInfo', params)
        this.qrCodeUrl = result.data.downLink
        
        const options = {
          width: 150,
          height: 150,
          margin: 2
        }
        
        QRCode.toCanvas(this.$refs.qrcodeCanvas, this.qrCodeUrl, options, error => {
          if (error) console.error(error)
        })
        
        this.showQRCode = true
        this.$message.success('二维码生成成功！')
      } catch (error) {
        console.error('生成二维码失败:', error)
      }
    },

    // 获取统计信息
    async getStatistics() {
      try {
        this.validateInput()
        const params = { url: this.link }
        if (this.password) params.pwd = this.password
        
        const result = await this.callAPI('/v2/linkInfo', params)
        this.statisticsData = result.data
        this.$message.success('统计信息获取成功！')
      } catch (error) {
        console.error('获取统计信息失败:', error)
      }
    },

    // 构建Markdown链接
    buildMarkdown(title, url) {
      return `[${title}](${url})`
    },

    // 复制成功
    onCopy() {
      this.$message.success('复制成功')
    },

    // 复制失败
    onError() {
      this.$message.error('复制失败')
    },

    // 文件点击处理
    handleFileClick(file) {
      if (file.parserUrl) {
        openNoReferrer(file.parserUrl)
      } else {
        this.$message.warning('该文件暂无下载链接')
      }
    },

    // 获取剪切板内容
    async getPaste(isManual = false) {
      try {
        const text = (await navigator.clipboard.readText() || '').trim()

        const shortInfo = this.expandShortFormat(text)
        if (shortInfo) {
          if (shortInfo.link !== this.link || shortInfo.pwd !== this.password) {
            this.password = shortInfo.pwd
            this.link = shortInfo.link
            this.updateDirectLink()
            if (!this.hasClipboardSuccessTip) {
              this.$message.success(`自动识别分享成功, 网盘类型: ${shortInfo.name}; 分享URL ${this.link}; 分享密码: ${this.password || '空'}`)
              this.hasClipboardSuccessTip = true
            }
          } else {
            this.$message.warning(`[${shortInfo.name}]分享信息无变化`)
          }
          this.hasWarnedNoLink = false
          return
        }
        
        const linkInfo = parserUrl.parseLink(text)
        const pwd = parserUrl.parsePwd(text) || ''
        
        if (linkInfo.link) {
          if (linkInfo.link !== this.link || pwd !== this.password) {
            this.password = pwd
            this.link = linkInfo.link
            // 更新智能直链（包含认证参数）
            this.updateDirectLink()
            // 聚焦期间只提示一次
            if (!this.hasClipboardSuccessTip) {
              this.$message.success(`自动识别分享成功, 网盘类型: ${linkInfo.name}; 分享URL ${this.link}; 分享密码: ${this.password || '空'}`)
              this.hasClipboardSuccessTip = true
            }
          } else {
            this.$message.warning(`[${linkInfo.name}]分享信息无变化`)
          }
          this.hasWarnedNoLink = false // 有效链接后重置
        } else {
          if (isManual || !this.hasWarnedNoLink) {
            this.$message.warning("未能提取到分享链接, 该分享可能尚未支持, 你可以复制任意网盘/音乐App的分享到该页面, 系统智能识别")
            this.hasWarnedNoLink = true
          }
        }
      } catch (error) {
        console.error('读取剪切板失败:', error)
        if (isManual) {
          this.$message.warning('读取剪切板失败，请手动粘贴链接到输入框')
        }
      }
    },

    // 获取统计信息
    async getInfo() {
      try {
        const response = await axios.get('/v2/statisticsInfo')
        if (response.data.success) {
          this.node1Info = response.data.data
        }
      } catch (error) {
        console.error('获取统计信息失败:', error)
      }
    },

    // 获取版本号
    async getBuildVersion() {
      try {
        const response = await axios.get('/v2/build-version')
        this.buildVersion = response.data.data
      } catch (error) {
        console.error('获取版本号失败:', error)
        this.buildVersion = 'unknown'
      }
    },

    // 检查演练场是否启用
    async checkPlaygroundEnabled() {
      try {
        const result = await playgroundApi.getStatus()
        if (result && result.data) {
          this.playgroundEnabled = result.data.enabled === true
        }
      } catch (error) {
        console.error('检查演练场状态失败:', error)
        this.playgroundEnabled = false
      }
    },

    // 新增切换目录树展示模式方法
    setDirectoryViewMode(mode) {
      this.directoryViewMode = mode
    },

    // 文件名和类型提取方法（复用 DirectoryTree 的静态方法）
    extractFileNameAndExt(url) {
      return fileTypeUtils.extractFileNameAndExt(url)
    },
    getFileTypeClass(file) {
      return fileTypeUtils.getFileTypeClass(file)
    },
    ackRisk() {
      window.localStorage.setItem('nfd_risk_ack', '1')
      this.showRiskDialog = false
    },
    copyShowFileLink() {
      const url = `${this.baseUrl}/showFile?url=${encodeURIComponent(this.downloadUrl)}`
      navigator.clipboard.writeText(url).then(() => {
        ElMessage.success('文件分享链接已复制！')
      })
    },
    copyShowListLink() {
      const url = `${this.baseUrl}/showList?url=${encodeURIComponent(this.link)}`
      navigator.clipboard.writeText(url).then(() => {
        ElMessage.success('目录分享链接已复制！')
      })
    },

    truncateMsg(msg) {
      if (!msg) return ''
      return msg.length > 150 ? msg.slice(0, 150) + '...' : msg
    },

    copyErrorDetails() {
      const text = `分享链接：${this.link}
分享密码：${this.password || ''}
错误信息：${JSON.stringify(this.errorDetail, null, 2)}`;
      navigator.clipboard.writeText(text).then(() => {
        this.$message.success('已复制分享信息和错误详情');
        window.open(`${this.githubRepoUrl}/issues/new`, '_blank', 'noopener,noreferrer');
      }).catch(() => {
        this.$message.error('复制失败');
      });
    },
    
    // 跳转到客户端链接页面
    async goToClientLinks() {
      this.normalizeShortcutInput()
      // 验证输入
      if (!this.link.trim()) {
        this.$message.warning('请先输入分享链接')
        return
      }

      if (!this.link.startsWith("https://") && !this.link.startsWith("http://")) {
        this.$message.error("请输入有效链接!")
        return
      }

      try {
        // 显示加载状态
        this.isLoading = true
        
        // 直接使用 axios 请求客户端链接 API，因为它的响应格式与其他 API 不同
        const params = { url: this.link }
        if (this.password) params.pwd = this.password
        
        // 添加认证参数
        const authParam = await this.generateAuthParam()
        if (authParam) params.auth = authParam
        
        const response = await axios.get(`${this.baseAPI}/v2/clientLinks`, { params })
        const result = response.data
        
        // 处理包装格式的响应
        const clientData = result.data || result
        
        if (clientData.success) {
          // 将数据存储到 sessionStorage，供客户端链接页面使用
          sessionStorage.setItem('clientLinksData', JSON.stringify(clientData))
          sessionStorage.setItem('clientLinksForm', JSON.stringify({
            shareUrl: this.link,
            password: this.password
          }))
          
          // 跳转到客户端链接页面
          this.$router.push('/clientLinks')
          this.$message.success('客户端链接生成成功，正在跳转...')
        } else {
          this.$message.error(clientData.error || '生成客户端链接失败')
        }
      } catch (error) {
        console.error('生成客户端链接失败:', error)
        this.$message.error('生成客户端链接失败')
      } finally {
        this.isLoading = false
      }
    },
    
    // ========== 捐赠账号相关方法 ==========
    
    // 捐赠弹窗中网盘类型变更
    onDonatePanTypeChange(panType) {
      const types = this.getDonateAuthTypes()
      this.donateConfig.authType = types.length > 0 ? types[0].value : 'cookie'
      this.donateConfig.username = ''
      this.donateConfig.password = ''
      this.donateConfig.token = ''
      this.donateConfig.remark = ''
    },
    
    // 获取捐赠弹窗支持的认证类型
    getDonateAuthTypes() {
      const pt = (this.donateConfig.panType || '').toLowerCase()
      const allTypes = {
        cookie: { label: 'Cookie', value: 'cookie' },
        accesstoken: { label: 'AccessToken', value: 'accesstoken' },
        authorization: { label: 'Authorization', value: 'authorization' },
        password: { label: '用户名密码', value: 'password' },
        custom: { label: '自定义', value: 'custom' }
      }
      switch (pt) {
        case 'qk': case 'uc': return [allTypes.cookie]
        case 'fj': case 'iz': return [allTypes.password]
        case 'ye': return [allTypes.password, allTypes.authorization]
        default: return Object.values(allTypes)
      }
    },
    
    // 提交捐赠账号（调用后端 API）
    async submitDonateAccount() {
      if (!this.donateConfig.panType) {
        this.$message.warning('请选择网盘类型')
        return
      }
      if (!this.donateConfig.token && !this.donateConfig.username) {
        this.$message.warning('请填写认证信息（Cookie/Token 或 用户名密码）')
        return
      }
      
      this.donateSubmitting = true
      try {
        // 只提交当前认证方式实际用到的字段，避免切换认证类型后遗留的用户名/密码脏数据被一起提交
        const isPasswordAuth = this.donateConfig.authType === 'password'
        const payload = {
          panType: this.donateConfig.panType,
          authType: this.donateConfig.authType,
          username: isPasswordAuth ? (this.donateConfig.username || '') : '',
          password: isPasswordAuth ? (this.donateConfig.password || '') : '',
          token: isPasswordAuth ? '' : (this.donateConfig.token || ''),
          remark: this.donateConfig.remark || ''
        }
        const response = await axios.post(`${this.baseAPI}/v2/donateAccount`, payload)
        if (response.data?.code !== 200) {
          this.$message.error(response.data?.msg || '捐赠失败')
          return
        }
        this.$message.success(`已捐赠 ${this.getPanDisplayName(this.donateConfig.panType)} 账号，感谢您的贡献！`)
        
        // 重置表单
        this.donateConfig.username = ''
        this.donateConfig.password = ''
        this.donateConfig.token = ''
        this.donateConfig.remark = ''
        
        // 刷新计数
        await this.loadDonateAccountCounts()
      } catch (e) {
        console.error('捐赠账号失败:', e)
        this.$message.error('捐赠失败，请稍后重试')
      } finally {
        this.donateSubmitting = false
      }
    },
    
    // 从后端加载捐赠账号数量统计
    async loadDonateAccountCounts() {
      try {
        const response = await axios.get(`${this.baseAPI}/v2/donateAccountCounts`)
        // 解包可能的 JsonResult 嵌套
        let data = response.data
        while (data && data.data !== undefined && data.code !== undefined) {
          data = data.data
        }

        if (data && typeof data === 'object') {
          this.donatedAccountsEnabled = data.enabled === true
          // 兼容新结构: { active: {...}, inactive: {...} }
          if (data.active && data.inactive) {
            if (data.active.total === undefined) {
              data.active.total = Object.entries(data.active)
                .filter(([k, v]) => k !== 'total' && typeof v === 'number')
                .reduce((s, [, v]) => s + v, 0)
            }
            if (data.inactive.total === undefined) {
              data.inactive.total = Object.entries(data.inactive)
                .filter(([k, v]) => k !== 'total' && typeof v === 'number')
                .reduce((s, [, v]) => s + v, 0)
            }
            this.donateAccountCounts = data
          } else {
            // 兼容旧结构: { QK: 3, total: 4 }
            const active = { ...data }
            if (active.total === undefined) {
              active.total = Object.entries(active)
                .filter(([k, v]) => k !== 'total' && typeof v === 'number')
                .reduce((s, [, v]) => s + v, 0)
            }
            this.donateAccountCounts = {
              active,
              inactive: { total: 0 }
            }
          }
        }
      } catch (e) {
        console.error('加载捐赠账号统计失败:', e)
      }
    },

    // ===== 下载器相关方法 =====
    openAria2Dialog() {
      this.aria2DialogVisible = true
    },
    onDownloaderTypeChange() {
      const defaults = {
        motrix: 'http://localhost:16800/jsonrpc',
        gopeed: 'http://localhost:9999/api/v1',
        aria2: 'http://localhost:6800/jsonrpc',
        thunder: ''
      }

      // 切换类型时先清空旧连接状态，避免显示残留版本信息
      this.aria2Connected = false
      this.aria2Version = ''

      if (defaults[this.aria2ConfigForm.downloaderType] !== undefined) {
        this.aria2ConfigForm.rpcUrl = defaults[this.aria2ConfigForm.downloaderType]
      }

      // 非迅雷类型在切换后自动静默重测，刷新连接状态
      if (this.aria2ConfigForm.downloaderType !== 'thunder') {
        this.$nextTick(() => this.testAria2Connection(true))
      }
    },
    async testAria2Connection(silent = false) {
      this.aria2Testing = true
      try {
        if (this.aria2ConfigForm.downloaderType === 'thunder') {
          const result = await testConnection()
          this.aria2Connected = result.connected
          this.aria2Version = result.version || 'JS-SDK'
          if (!silent) {
            if (result.connected) this.$message.success('迅雷 JS-SDK 已就绪')
            else this.$message.error('迅雷客户端未检测到，请确认已安装并启动迅雷')
          }
          return
        }
        const result = await testConnection(
          this.aria2ConfigForm.rpcUrl,
          this.aria2ConfigForm.rpcSecret
        )
        if (result.connected) {
          this.aria2Connected = true
          this.aria2Version = result.version || ''
          if (!silent) this.$message.success(`连接成功：${this.downloaderTypeName} ${this.aria2Version}`)
        } else {
          this.aria2Connected = false
          this.aria2Version = ''
          if (!silent) this.$message.error('连接失败：请检查下载器是否启动')
        }
      } catch (e) {
        this.aria2Connected = false
        this.aria2Version = ''
        if (!silent) this.$message.error('连接失败：' + e.message)
      } finally {
        this.aria2Testing = false
      }
    },
    async autoDetectDownloader() {
      this.aria2AutoDetecting = true
      try {
        const result = await autoDetect(this.aria2ConfigForm.rpcSecret)
        if (result.found) {
          this.aria2ConfigForm.rpcUrl = result.rpcUrl
          this.aria2ConfigForm.downloaderType = result.type || 'aria2'
          this.aria2Connected = true
          this.aria2Version = result.version || ''
          this.$message.success(`检测到 ${this.downloaderTypeName} ${this.aria2Version}`)
        } else {
          try {
            await ElMessageBox.confirm(
              '未检测到本地下载器，是否切换为迅雷下载？',
              '下载器未检测到',
              {
                confirmButtonText: '使用迅雷',
                cancelButtonText: '取消',
                type: 'warning'
              }
            )
            this.aria2ConfigForm.downloaderType = 'thunder'
            this.aria2ConfigForm.rpcUrl = ''
            saveConfig(this.aria2ConfigForm)
            this.$message.success('已切换并保存为迅雷下载器配置')
            this.aria2DialogVisible = true
            await this.testAria2Connection(true)
          } catch {
            this.$message.warning('未检测到本地下载器，请确认 Motrix/Gopeed/Aria2 正在运行')
          }
        }
      } catch (e) {
        this.$message.error('自动检测失败：' + e.message)
      } finally {
        this.aria2AutoDetecting = false
      }
    },
    saveAria2Config() {
      saveConfig(this.aria2ConfigForm)
      this.$message.success('下载器配置已保存')
      this.aria2DialogVisible = false
      // 保存后自动测试连接
      this.testAria2Connection(true)
    },
    getAria2Config() {
      const cfg = getConfig()
      if (cfg) {
        this.aria2ConfigForm = { ...this.aria2ConfigForm, ...cfg }
        // 启动后静默测试连接
        this.testAria2Connection(true)
      }
    },
    async handleAria2Download() {
      if (!this.downloadUrl) return
      this.aria2Downloading = true
      try {
        const headers = this.parseResult.data?.otherParam?.downloadHeaders || {}
        const fileName = this.parseResult.data?.fileInfo?.fileName || ''
        await addDownload(this.downloadUrl, headers, fileName, this.aria2ConfigForm)
        this.$message.success('已发送到下载器')
      } catch (e) {
        this.$message.error('发送失败：' + e.message)
      } finally {
        this.aria2Downloading = false
      }
    },
    async handleStreamDownload() {
      if (this.streamDownloadBusy || !this.canStreamDownload) return
      const url = this.downloadUrl
      const info = this.parseResult?.data?.fileInfo || {}
      const suggestedName = String(info.fileName || 'download').replace(/[\\/:*?"<>|]/g, '_')
      const size = Number(info.size)
      const total = Number.isSafeInteger(size) && size > 0 ? size : 0
      this.streamDownloadBusy = true
      this.streamDownloadTotal = total
      this.streamDownloadPercent = 0
      this.streamDownloadStatus = '选择新文件，或选择上次暂停的文件继续'
      try {
        const handle = await window.showSaveFilePicker({ suggestedName })
        const controller = new AbortController()
        this.streamDownloadController = controller
        this.streamDownloadStatus = '正在连接下载地址'
        await saveDownloadStream(url, handle, {
          signal: controller.signal,
          total,
          onProgress: (position, existing) => {
            const phase = position <= existing ? '正在校验已保存部分' : '正在保存'
            const processedSize = (position / 1048576).toFixed(1)
            this.streamDownloadPercent = total ? Math.floor(position / total * 100) : 0
            this.streamDownloadStatus = total
              ? `${phase} ${processedSize} / ${(total / 1048576).toFixed(1)} MiB`
              : `${phase} ${processedSize} MiB`
          }
        })
        this.$message.success('文件已保存')
      } catch (error) {
        if (error.name === 'AbortError') {
          if (this.streamDownloadController) this.$message.info('已暂停，下次选择同一文件继续')
        } else {
          this.$message.error(error.message || '流式下载失败')
        }
      } finally {
        this.streamDownloadBusy = false
        this.streamDownloadController = null
      }
    },
    openUrl(url) {
      openNoReferrer(url)
    },
    async loadDirectoryParseSupportedPans() {
      try {
        const result = await this.callAPI('/v2/supportedParsePans', {})
        if (result.data && Array.isArray(result.data)) {
          this.directoryParseSupportedPans = result.data.map(p => (typeof p === 'string' ? p.toLowerCase() : p))
        }
      } catch (e) {
        // 静默失败，使用默认列表
      }
    }
  },
  
  mounted() {
    // 从localStorage读取设置
    const savedAutoRead = window.localStorage.getItem("autoReadClipboard")
    if (savedAutoRead !== null) {
      this.autoReadClipboard = savedAutoRead === 'true'
    }

    // 加载认证配置
    this.loadAuthConfig()

    // 加载捐赠账号统计
    this.loadDonateAccountCounts()

    // 获取初始统计信息
    this.getInfo()

    // 获取版本号
    this.getBuildVersion()

    // 检查演练场是否启用
    this.checkPlaygroundEnabled()

    // 初始化下载器配置
    this.getAria2Config()

    // 拉取后端网盘支持列表（用于 type:key@pwd 短格式）
    this.getPanList()

    // 自动读取剪切板
    if (this.autoReadClipboard) {
      this.getPaste()
    }

    // 监听窗口焦点事件
    this._onFocusHandler = () => {
      if (this.autoReadClipboard) {
        this.hasClipboardSuccessTip = false // 聚焦时重置，只提示一次
        this.getPaste()
      }
    }
    window.addEventListener('focus', this._onFocusHandler)

    // 首次打开页面弹出风险提示
    if (!window.localStorage.getItem('nfd_risk_ack')) {
      this.showRiskDialog = true
    }
  },

  beforeUnmount() {
    this.streamDownloadController?.abort()
    if (this._onFocusHandler) {
      window.removeEventListener('focus', this._onFocusHandler)
    }
  },

  watch: {
    downloadUrl(val) {
      if (!val) {
        this.$router.push('/')
      }
    },
    autoReadClipboard(val) {
      window.localStorage.setItem("autoReadClipboard", val)
    }
  }
}
</script>

<style>
.stream-download-status {
  margin: 16px 0;
}

.stream-download-status-row {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 6px;
}

.stream-download-status-row p {
  margin: 0;
}

[v-cloak] { display: none; }

body {
  background-color: #f5f7fa;
  color: #2c3e50;
  margin: 0;
  padding: 0;
}
body.dark-theme {
  background-color: #181818;
  color: #ffffff;
}

#app {
  /* 不设置 background-color */
  font-family: 'Avenir', Helvetica, Arial, sans-serif;
  -webkit-font-smoothing: antialiased;
  -moz-osx-font-smoothing: grayscale;
  color: #2c3e50;
  margin: auto;
  padding: 1em;
  max-width: 900px;
}

#app.dark-theme {
  /* 不设置 background-color */
  color: #ffffff;
}

.box-card {
  flex: 1;
  margin-top: 4em !important;
  margin-bottom: 4em !important;
  opacity: 1 !important; /* 只要不透明 */
  background: #fff;
  border-radius: 12px;
  box-shadow: 0 10px 30px rgba(0,0,0,0.08);
  border: none;
}

#app.dark-theme .box-card {
  background: #232323 !important;
  color: #fff !important;
  box-shadow: 0 10px 30px rgba(0,0,0,0.3);
  border: none;
}

@media screen and (max-width: 700px) {
  #app {
    padding-left: 0 !important;
    padding-right: 0 !important;
    margin: 0 !important; /* 关键：去掉 auto 居中 */
    max-width: 100vw !important;
  }
  #app .box-card {
    margin: 1em 4px !important; /* 上下1em，左右4px */
    width: auto !important;
    max-width: 100vw !important;
    box-sizing: border-box;
  }
}

.grid-content {
  margin-top: 1em;
  border-radius: 4px;
  min-height: 50px;
}

.el-select .el-input {
  width: 130px;
}

.directory-tree-container {
  margin-top: 20px;
  padding: 20px;
  border: 1px solid #e4e7ed;
  border-radius: 8px;
  background-color: #fafafa;
}

#app.dark-theme .directory-tree-container {
  background-color: #2d2d2d;
  border-color: #404040;
}

.download h3 {
  margin-top: 2em;
}

.download button {
  margin-right: 0.5em;
  margin-left: 0.5em;
}

.typo {
  text-align: left;
}

.typo a {
  color: #0077ff;
}

#app.dark-theme .typo a {
  color: #4a9eff;
}

hr {
  height: 10px;
  margin-bottom: .8em;
  border: none;
  border-bottom: 1px solid rgba(0, 0, 0, .12);
}

#app.dark-theme hr {
  border-bottom-color: rgba(255, 255, 255, .12);
}

.feedback-bar {
  width: 100%;
  text-align: right;
  padding: 10px 10px 0 0;
}
.feedback-link {
  color: #888;
  font-weight: 500;
  font-size: 0.98rem;
  text-decoration: none;
  border: none;
  border-radius: 5px;
  padding: 2px 10px;
  background: transparent;
  transition: background 0.2s, color 0.2s;
  display: inline-flex;
  align-items: center;
  gap: 5px;
  margin-left: 6px;
}
.feedback-link:first-child { margin-left: 0; }
.feedback-link:hover {
  background: #f0f0f0;
  color: #333;
}
.dark-theme .feedback-link {
  background: transparent;
  color: #bbb;
  border: none;
}
.dark-theme .feedback-link:hover {
  background: #333;
  color: #fff;
}
.feedback-link.mini {
  font-size: 0.92rem;
  padding: 2px 8px;
  border-radius: 4px;
}
.feedback-icon {
  font-size: 1em;
  color: #888;
  margin-right: 2px;
}
.feedback-link:hover .feedback-icon {
  color: #333;
}
.feedback-link:nth-child(2) .feedback-icon { color: #333; }
.feedback-link:nth-child(3) .feedback-icon { color: #f39c12; }
.dark-theme .feedback-icon {
  color: #bbb;
}
.dark-theme .feedback-link:nth-child(2) .feedback-icon { color: #fff; }
.dark-theme .feedback-link:nth-child(3) .feedback-icon { color: #f7ca77; }
.feedback-link:nth-child(4) .feedback-icon { color: #409eff; }
.dark-theme .feedback-link:nth-child(4) .feedback-icon { color: #4a9eff; }

.project-intro {
  margin: 0 auto 18px auto;
  max-width: 700px;
  text-align: center;
  color: #888;
  font-size: 1.02rem;
}
.intro-title {
  font-size: 1.18rem;
  font-weight: bold;
  margin-bottom: 4px;
  color: #666;
}
.intro-desc {
  color: #888;
  font-size: 0.98rem;
  line-height: 1.7;
}
.parse-file-meta {
  margin-left: 10px;
  display: inline-flex;
  gap: 6px;
  flex-wrap: wrap;
  vertical-align: middle;
}
.dark-theme .project-intro, .dark-theme .intro-title, .dark-theme .intro-desc {
  color: #bbb;
}
.dark-theme .intro-title {
  color: #eee;
}
.file-meta-info-card {
  margin: 18px auto 0 auto;
  max-width: 600px;
  background: #f8f9fa;
  border-radius: 10px;
  box-shadow: 0 2px 8px rgba(0,0,0,0.06);
  padding: 18px 24px 12px 24px;
  font-size: 1.02rem;
  color: #333;
}
#app.dark-theme .file-meta-info-card {
  background: #232323;
  color: #eee;
  box-shadow: 0 2px 8px rgba(0,0,0,0.18);
}
.file-meta-row {
  display: flex;
  align-items: center;
  margin-bottom: 10px;
  font-size: 1.01em;
}
.file-meta-label {
  min-width: 90px;
  color: #888;
  font-weight: 500;
  margin-right: 8px;
}
#app.dark-theme .file-meta-label {
  color: #bbb;
}
.file-meta-link {
  color: #409eff;
  word-break: break-all;
  text-decoration: underline;
}
#app.dark-theme .file-meta-link {
  color: #4a9eff;
}
#app.dark-theme .jv-container {
  background: #232323 !important;
  color: #eee !important;
  border-color: #444 !important;
}

/* 下载器状态指示点 */
.aria2-status-dot {
  display: inline-block;
  width: 8px;
  height: 8px;
  border-radius: 50%;
  margin-right: 5px;
}
.aria2-status-dot.connected { background: #67c23a; }
.aria2-status-dot.disconnected { background: #909399; }

/* 下载器配置区块 */
.aria2-config-section {
  margin-bottom: 14px;
}
.aria2-config-title {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  color: var(--el-text-color-secondary);
  margin-bottom: 6px;
}

/* 下载结果卡片 */
.download-result-card {
  margin-top: 10px;
}

/* 调试命令区 */
.debug-cmd-section {
  margin-bottom: 14px;
}
.debug-cmd-label {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  margin-bottom: 4px;
}
#app.dark-theme .jv-key {
  color: #4a9eff !important;
}
#app.dark-theme .jv-number {
  color: #f39c12 !important;
}
#app.dark-theme .jv-string {
  color: #27ae60 !important;
}
#app.dark-theme .jv-boolean {
  color: #e67e22 !important;
}
#app.dark-theme .jv-null {
  color: #e74c3c !important;
}
#app.jv-container .jv-item.jv-object {
    color: #32ba6d;
}

.feedback-bar {
  width: 100%;
  margin: 0 auto;        /* 居中 */
  text-align: right;
  box-sizing: border-box;
}

@media screen and (max-width: 700px) {
  .feedback-bar {
    max-width: 480px;    /* 和移动端卡片宽度一致 */
    padding-right: 8px;  /* 和卡片内容对齐 */
    padding-left: 8px;
  }
}

.jv-container.jv-light .jv-item.jv-object {
  color: #888;
}

/* 版本号显示样式 */
.version-info {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-top: 20px;
  margin-bottom: 20px;
  padding: 0 10px;
}

.version-text {
  font-size: 0.85rem;
  color: #999;
  font-weight: 400;
}

#app.dark-theme .version-text {
  color: #666;
}

.playground-link {
  font-size: 0.85rem;
  color: #409eff;
  text-decoration: none;
}

.playground-link:hover {
  color: #66b1ff;
}

#app.dark-theme .playground-link {
  color: #4a9eff;
}

#app.dark-theme .playground-link:hover {
  color: #66b1ff;
}

/* 认证配置按钮样式 */
.auth-config-btn-active {
  animation: auth-pulse 2s infinite;
}

@keyframes auth-pulse {
  0% {
    box-shadow: 0 0 0 0 rgba(64, 158, 255, 0.4);
  }
  70% {
    box-shadow: 0 0 0 6px rgba(64, 158, 255, 0);
  }
  100% {
    box-shadow: 0 0 0 0 rgba(64, 158, 255, 0);
  }
}

/* 认证配置弹窗暗色模式适配 */
#app.dark-theme .el-dialog {
  background: #2d2d2d;
}

#app.dark-theme .el-dialog__title {
  color: #eee;
}

#app.dark-theme .el-form-item__label {
  color: #ccc;
}

/* 解析按钮专用配色：亮色浅绿，暗色深绿 */
.parse-action-btn.el-button--success {
  --el-button-bg-color: #7fcb96;
  --el-button-border-color: #7fcb96;
  --el-button-text-color: #f7fff9;
  --el-button-hover-bg-color: #93d8a8;
  --el-button-hover-border-color: #93d8a8;
  --el-button-active-bg-color: #69b884;
  --el-button-active-border-color: #69b884;
}

#app.dark-theme .parse-action-btn.el-button--success,
body.dark-theme .parse-action-btn.el-button--success {
  --el-button-bg-color: #1f6b3a;
  --el-button-border-color: #1f6b3a;
  --el-button-text-color: #ecf9f0;
  --el-button-hover-bg-color: #2b7d49;
  --el-button-hover-border-color: #2b7d49;
  --el-button-active-bg-color: #185731;
  --el-button-active-border-color: #185731;
}
</style>
