package com.sjhy.plugin.mcp.tools;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.ModalityState;
import com.intellij.openapi.diagnostic.Logger;
import com.sjhy.plugin.dto.SettingsStorageDTO;
import com.sjhy.plugin.entity.Template;
import com.sjhy.plugin.entity.TemplateGroup;
import com.sjhy.plugin.mcp.McpTool;
import com.sjhy.plugin.service.SettingsStorageService;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

/**
 * 模板写操作支撑（create_template / update_template / delete_template 及分组写工具共用）
 * <p>
 * 职责：参数校验、分组/模板存在性校验、写时复制提交（只替换集合引用，不改动读方持有的旧集合）、
 * 修改后落盘。写操作统一在 EDT 上执行（ModalityState.any，避免模态对话框打开时挂起），
 * 落盘在当前 MCP 线程（非 EDT）调用
 * {@link com.intellij.openapi.application.Application#saveSettings()}（非 EDT 调用不会弹进度窗）。
 *
 * @author makejava
 * @version 1.0.0
 * @since 2024/01/01
 */
public final class TemplateWriteSupport {

    private static final Logger LOG = Logger.getInstance(TemplateWriteSupport.class);

    private TemplateWriteSupport() {
        throw new UnsupportedOperationException();
    }

    /**
     * 在 EDT 上执行写操作并在成功后落盘
     *
     * @param mutation 修改逻辑（内部抛 IllegalArgumentException 表示参数/校验失败）
     * @return 工具返回结果（已附加 saved 与可选 warning）
     */
    static Map<String, Object> write(Supplier<Map<String, Object>> mutation) {
        Map<String, Object> result;
        try {
            result = onEdt(mutation);
        } catch (RuntimeException e) {
            // invokeAndWait 可能包装异常，取出原始 IllegalArgumentException 保持错误文案清晰
            IllegalArgumentException cause = findIllegalArgument(e);
            if (cause != null && cause != e) {
                throw cause;
            }
            throw e;
        }
        if (result == null) {
            result = new LinkedHashMap<>();
        }
        try {
            ApplicationManager.getApplication().saveSettings();
            result.put("saved", true);
        } catch (Exception e) {
            String msg = e.getMessage() == null ? e.getClass().getName() : e.getMessage();
            LOG.warn("EasyCode MCP 配置落盘失败: " + msg, e);
            result.put("saved", false);
            result.put("warning", "配置已修改并在内存中生效，但落盘失败: " + msg);
        }
        return result;
    }

    /**
     * 在 EDT 上执行修改（ModalityState.any：模态对话框打开时仍可执行）
     *
     * @param mutation 修改逻辑
     * @return 修改结果
     */
    private static Map<String, Object> onEdt(Supplier<Map<String, Object>> mutation) {
        if (ApplicationManager.getApplication().isDispatchThread()) {
            return mutation.get();
        }
        AtomicReference<Map<String, Object>> reference = new AtomicReference<>();
        ApplicationManager.getApplication().invokeAndWait(() -> reference.set(mutation.get()), ModalityState.any());
        return reference.get();
    }

    /**
     * 在异常链中查找 IllegalArgumentException
     *
     * @param throwable 异常
     * @return 找到的 IllegalArgumentException，未找到返回 null
     */
    private static IllegalArgumentException findIllegalArgument(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof IllegalArgumentException) {
                return (IllegalArgumentException) current;
            }
            current = current.getCause();
        }
        return null;
    }

    /**
     * 读取当前设置存储
     *
     * @return 设置存储
     */
    static SettingsStorageDTO storage() {
        return SettingsStorageService.getSettingsStorage();
    }

    /**
     * 要求模板分组存在
     *
     * @param storage   设置存储
     * @param groupName 分组名
     * @return 分组对象
     */
    static TemplateGroup requireGroup(SettingsStorageDTO storage, String groupName) {
        Map<String, TemplateGroup> groupMap = storage.getTemplateGroupMap();
        if (groupMap == null || !groupMap.containsKey(groupName) || groupMap.get(groupName) == null) {
            throw new IllegalArgumentException("模板分组不存在: " + groupName
                    + "，可用分组: " + groupNames(storage) + "（可用 list_templates 查询）");
        }
        return groupMap.get(groupName);
    }

    /**
     * 要求分组内模板存在
     *
     * @param group        分组对象
     * @param groupName    分组名（错误文案用）
     * @param templateName 模板名
     * @return 模板对象
     */
    static Template requireTemplate(TemplateGroup group, String groupName, String templateName) {
        List<Template> templates = group.getElementList();
        if (templates != null) {
            for (Template template : templates) {
                if (template != null && templateName.equals(template.getName())) {
                    return template;
                }
            }
        }
        throw new IllegalArgumentException("模板 " + templateName + " 不存在于分组 " + groupName
                + "，该分组可用模板: " + templateNames(group) + "（可用 get_template 查询）");
    }

    /**
     * 分组内模板名列表
     *
     * @param group 分组对象（可为 null）
     * @return 模板名列表
     */
    static List<String> templateNames(TemplateGroup group) {
        List<String> names = new ArrayList<>();
        if (group != null && group.getElementList() != null) {
            for (Template template : group.getElementList()) {
                if (template != null) {
                    names.add(template.getName());
                }
            }
        }
        return names;
    }

    /**
     * 全部分组名列表
     *
     * @param storage 设置存储
     * @return 分组名列表
     */
    static List<String> groupNames(SettingsStorageDTO storage) {
        List<String> names = new ArrayList<>();
        if (storage.getTemplateGroupMap() != null) {
            names.addAll(storage.getTemplateGroupMap().keySet());
        }
        return names;
    }

    /**
     * 必填且非空非纯空白的字符串参数
     *
     * @param args 工具入参
     * @param name 参数名
     * @return 参数值
     */
    static String requireNonBlankArg(Map<String, Object> args, String name) {
        String value = GenerateSupport.requiredString(args, name);
        if (value.trim().isEmpty()) {
            throw new IllegalArgumentException("参数 " + name + " 不能为空白字符串");
        }
        return value;
    }

    /**
     * 必填代码内容参数（允许空字符串）
     *
     * @param args 工具入参
     * @param name 参数名
     * @return 参数值
     */
    static String requiredCodeArg(Map<String, Object> args, String name) {
        if (!args.containsKey(name) || args.get(name) == null) {
            throw new IllegalArgumentException("参数 " + name + " 为必填项");
        }
        return String.valueOf(args.get(name));
    }

    /**
     * 可选且传入时非空非纯空白的字符串参数
     *
     * @param args 工具入参
     * @param name 参数名
     * @return 参数值，未传返回 null
     */
    static String optionalNonBlankArg(Map<String, Object> args, String name) {
        if (!args.containsKey(name) || args.get(name) == null) {
            return null;
        }
        String value = String.valueOf(args.get(name));
        if (value.trim().isEmpty()) {
            throw new IllegalArgumentException("参数 " + name + " 不能为空白字符串");
        }
        return value;
    }

    /**
     * 复制分组模板列表（elementList 为 null 时按空列表处理）
     *
     * @param group 分组对象
     * @return 新列表（浅拷贝，元素为原 Template 引用；需要改内容时调用方必须替换元素）
     */
    static List<Template> copyGroupList(TemplateGroup group) {
        if (group == null || group.getElementList() == null) {
            return new ArrayList<>();
        }
        return new ArrayList<>(group.getElementList());
    }

    /**
     * 复制分组成员 map（templateGroupMap 为 null 时按空 map 处理）
     *
     * @param storage 设置存储
     * @return 新 map（浅拷贝，元素为原分组引用；需要改分组时必须复制分组或替换元素）
     */
    static Map<String, TemplateGroup> copyGroupMap(SettingsStorageDTO storage) {
        if (storage.getTemplateGroupMap() == null) {
            return new LinkedHashMap<>();
        }
        return new LinkedHashMap<>(storage.getTemplateGroupMap());
    }

    /**
     * 往 outputSchema 的 properties 追加统一的落盘字段
     *
     * @param properties 属性定义
     */
    static void putSavedProps(Map<String, Object> properties) {
        properties.put("saved", McpTool.booleanProp("配置是否已成功落盘；false 表示仅内存生效（见 warning）"));
        properties.put("warning", McpTool.stringProp("可选，落盘失败等告警信息"));
    }
}
