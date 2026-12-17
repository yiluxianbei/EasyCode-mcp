package com.sjhy.plugin.mcp.tools;

import com.sjhy.plugin.dto.SettingsStorageDTO;
import com.sjhy.plugin.entity.Template;
import com.sjhy.plugin.entity.TemplateGroup;
import com.sjhy.plugin.mcp.AbstractMcpTool;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * MCP 工具：新增模板
 * <p>
 * 在指定模板分组内追加一个模板（Velocity 模板源码），组内模板名不能重名。
 * 新增后立即对 preview_code / generate_code 生效并落盘。
 *
 * @author makejava
 * @version 1.0.0
 * @since 2024/01/01
 */
public class CreateTemplateTool extends AbstractMcpTool {

    @Override
    public String getName() {
        return "create_template";
    }

    @Override
    public String getDescription() {
        return "在指定模板分组内新增一个模板。"
                + "分组必须已存在；组内模板名不能重名。";
    }

    @Override
    public Map<String, Object> getInputSchema() {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("templateGroup", stringProp("模板分组名（必填，可用 list_templates 查询；不同分组同名模板内容不同）"));
        properties.put("name", stringProp("新模板名（必填，组内唯一，非空非纯空白）"));
        properties.put("code", stringProp("模板内容（必填，Velocity 模板源码，允许空字符串）"));
        return schema(properties, list("templateGroup", "name", "code"));
    }

    @Override
    public Map<String, Object> getOutputSchema() {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("templateGroup", stringProp("模板分组名"));
        properties.put("name", stringProp("新增的模板名"));
        properties.put("contentLength", intProp("模板内容字符数"));
        properties.put("templateCount", intProp("新增后组内模板数量"));
        properties.put("templates", stringArrayProp("新增后组内全部模板名"));
        TemplateWriteSupport.putSavedProps(properties);
        return schema(properties, list("templateGroup", "name", "contentLength", "templateCount", "templates", "saved"));
    }

    @Override
    public Object call(Map<String, Object> args) {
        String groupName = TemplateWriteSupport.requireNonBlankArg(args, "templateGroup");
        String name = TemplateWriteSupport.requireNonBlankArg(args, "name");
        String code = TemplateWriteSupport.requiredCodeArg(args, "code");
        return TemplateWriteSupport.write(() -> createTemplate(groupName, name, code));
    }

    /**
     * 新增模板（EDT 上执行）
     *
     * @param groupName 分组名
     * @param name      模板名
     * @param code      模板内容
     * @return 结果
     */
    private Map<String, Object> createTemplate(String groupName, String name, String code) {
        SettingsStorageDTO storage = TemplateWriteSupport.storage();
        TemplateGroup group = TemplateWriteSupport.requireGroup(storage, groupName);
        List<String> available = TemplateWriteSupport.templateNames(group);
        if (available.contains(name)) {
            throw new IllegalArgumentException("模板 " + name + " 已存在于分组 " + groupName
                    + "，如需修改请用 update_template，该分组现有模板: " + available);
        }
        List<Template> newList = TemplateWriteSupport.copyGroupList(group);
        newList.add(new Template(name, code));
        group.setElementList(newList);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("templateGroup", groupName);
        result.put("name", name);
        result.put("contentLength", code.length());
        result.put("templateCount", newList.size());
        result.put("templates", TemplateWriteSupport.templateNames(group));
        return result;
    }
}
