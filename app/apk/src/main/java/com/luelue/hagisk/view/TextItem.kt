package com.luelue.hagisk.view

import com.luelue.hagisk.R
import com.luelue.hagisk.databinding.DiffItem
import com.luelue.hagisk.databinding.ItemWrapper
import com.luelue.hagisk.databinding.RvItem

class TextItem(override val item: Int) : RvItem(), DiffItem<TextItem>, ItemWrapper<Int> {
    override val layoutRes = R.layout.item_text
}
