package net.rolibrt.itp_reminder.imports;

import com.alibaba.excel.converters.Converter;
import com.alibaba.excel.enums.CellDataTypeEnum;
import com.alibaba.excel.metadata.GlobalConfiguration;
import com.alibaba.excel.metadata.data.ReadCellData;
import com.alibaba.excel.metadata.data.WriteCellData;
import com.alibaba.excel.metadata.property.ExcelContentProperty;

import java.math.BigDecimal;

/**
 * The Duration column: a whole number, as a number cell or as text. The library's own converter cuts
 * 12.5 to 12 without a word; here such a cell is an import problem.
 */
public class WholeNumberConverter implements Converter<Integer> {

    @Override
    public Class<?> supportJavaTypeKey() {
        return Integer.class;
    }

    @Override
    public CellDataTypeEnum supportExcelTypeKey() {
        return CellDataTypeEnum.NUMBER;
    }

    @Override
    public Integer convertToJavaData(ReadCellData<?> cell, ExcelContentProperty property, GlobalConfiguration configuration) {
        BigDecimal number = cell.getNumberValue() != null ? cell.getNumberValue()
                : new BigDecimal(VehicleSheetReader.cellText(cell));
        // Throws for a fraction or a number outside int, which the reader turns into a problem
        return number.intValueExact();
    }

    @Override
    public WriteCellData<?> convertToExcelData(Integer value, ExcelContentProperty property, GlobalConfiguration configuration) {
        return new WriteCellData<>(BigDecimal.valueOf(value));
    }
}
