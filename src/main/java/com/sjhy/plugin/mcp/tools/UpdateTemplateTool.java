package com.sjhy.plugin.mcp.tools;

import com.sjhy.plugin.dto.SettingsStorageDTO;
import com.sjhy.plugin.entity.Template;
import com.sjhy.plugin.entity.TemplateGroup;
import com.sjhy.plugin.mcp.AbstractMcpTool;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * MCP 工具：修改模板
 * <p>
 * 修改指定模板的内容和/或模板名：newName 与 code 至少传一个，code 传空字符串表示清空内容，
 * newName 与当前名相同视为不改名，模板在组内顺序保持不变。修改后立即生效并落盘。
 *
 * @author makejava
 * @version 1.0.0
 * @since 2024/01/01
 */
public class UpdateTemplateTool extends AbstractMcpTool {

    @Override
    public String getName() {
        return "update_template";
    }

    @Override
    public String getDescription() {
        return "修改指定模板的内容和/或模板名：templateGroup + name 定位已有模板，newName 与 code 至少传一个。"
                + "code 传空字符串表示清空模板内容；传 newName 可改名（与当前名相同视为不改名，不能与同组其他模板重名）。";
    }

    @Override
    public Map<String, Object> getInputSchema() {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("templateGroup", stringProp("模板分组名（必填，可用 list_templates 查询）"));
        properties.put("name", stringProp("当前模板名（必填，可用 get_template 查询）"));
        properties.put("newName", stringProp("可选，新的模板名（非空非纯空白；不能与同组其他模板重名；与 name 相同视为不改名）"));
        properties.put("code", stringProp("可选，新的模板内容（Velocity 模板源码，允许空字符串表示清空；newName 与 code 至少传一个）"));
        return schema(properties, list("templateGroup", "name"));
    }

    @Override
    public Map<String, Object> getOutputSchema() {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("templateGroup", stringProp("模板分组名"));
        properties.put("oldName", stringProp("修改前的模板名"));
        properties.put("name", stringProp("修改后的模板名（未改名时与 oldName 相同）"));
        properties.put("renamed", booleanProp("本次是否改名"));
        properties.put("contentLength", intProp("修改后模板内容字符数"));
        properties.put("templateCount", intProp("组内模板数量"));
        TemplateWriteSupport.putSavedProps(properties);
        return schema(properties, list("templateGroup", "oldName", "name", "renamed", "contentLength", "templateCount", "saved"));
    }

    @Override
    public Object call(Map<String, Object> args) {
        String groupName = TemplateWriteSupport.requireNonBlankArg(args, "templateGroup");
        String name = TemplateWriteSupport.requireNonBlankArg(args, "name");
        String newName = TemplateWriteSupport.optionalNonBlankArg(args, "newName");
        boolean hasCode = args.containsKey("code") && args.get("code") != null;
        String code = hasCode ? String.valueOf(args.get("code")) : null;
        if (newName == null && !hasCode) {
            throw new IllegalArgumentException("参数 newName 与 code 不能同时缺省（至少传一个）");
        }
        boolean codeProvided = hasCode;
        return TemplateWriteSupport.write(() -> updateTemplate(groupName, name, newName, codeProvided, code));
    }

    /**
     * 修改模板（EDT 上执行）
     *
     * @param groupName    分组名
     * @param name         当前模板名
     * @param newName      新模板名（null 表示不改名）
     * @param codeProvided 是否传入 code
     * @param code         新模板内容
     * @return 结果
     */
    private Map<String, Object> updateTemplate(String groupName, String name, String newName,
                                               boolean codeProvided, String code) {
        SettingsStorageDTO storage = TemplateWriteSupport.storage();
        TemplateGroup group = TemplateWriteSupport.requireGroup(storage, groupName);
        Template current = TemplateWriteSupport.requireTemplate(group, groupName, name);
        List<Template> newList = TemplateWriteSupport.copyGroupList(group);

        int index = -1;
        for (int i = 0; i < newList.size(); i++) {
            Template template = newList.get(i);
            if (template != null && name.equals(template.getName())) {
                index = i;
                break;
            }
        }
        if (index < 0) {
            // 防御：requireTemplate 已确认存在，此处仅兜底
            throw new IllegalArgumentException("模板 " + name + " 不存在于分组 " + groupName
                    + "，该分组可用模板: " + TemplateWriteSupport.templateNames(group));
        }

        String finalName = name;
        boolean renamed = false;
        if (newName != null && !newName.equals(name)) {
            for (Template template : newList) {
                if (template != null && newName.equals(template.getName())) {
                    throw new IllegalArgumentException("模板名 " + newName + " 已存在于分组 " + groupName
                            + "，该分组现有模板: " + TemplateWriteSupport.templateNames(group));
                }
            }
            finalName = newName;
            renamed = true;
        }

        String finalCode = codeProvided ? code : current.getCode();
        newList.set(index, new Template(finalName, finalCode));
        group.setElementList(newList);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("templateGroup", groupName);
        result.put("oldName", name);
        result.put("name", finalName);
        result.put("renamed", renamed);
        result.put("contentLength", finalCode == null ? 0 : finalCode.length());
        result.put("templateCount", newList.size());
        return result;
    }
}
