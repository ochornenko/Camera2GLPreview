package com.media.camera.preview.adapter;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import java.util.List;

public class ItemAdapter<T> extends RecyclerView.Adapter<ItemAdapter.ViewHolder<T>> {

    private List<T> mItems;
    private final ItemListener<T> mListener;
    private final int mLayoutId;

    public ItemAdapter(List<T> items, ItemListener<T> listener, int layoutId) {
        mItems = items;
        mListener = listener;
        mLayoutId = layoutId;
    }

    @NonNull
    @Override
    @SuppressWarnings("unchecked")
    public ViewHolder<T> onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ViewHolder<T> holder = new ViewHolder<>((RecyclerViewRow<T>) LayoutInflater.from(parent.getContext())
                .inflate(mLayoutId, parent, false));
        holder.itemView.setOnClickListener(view -> {
            int position = holder.getBindingAdapterPosition();
            if (mListener != null && position != RecyclerView.NO_POSITION) {
                mListener.onItemClick(mItems.get(position));
            }
        });
        return holder;
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder<T> holder, int position) {
        holder.mRow.setData(mItems.get(position));
    }

    @Override
    public int getItemCount() {
        return mItems.size();
    }

    public void setItems(List<T> items) {
        DiffUtil.DiffResult diffResult = DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override
            public int getOldListSize() {
                return mItems.size();
            }

            @Override
            public int getNewListSize() {
                return items.size();
            }

            @Override
            public boolean areItemsTheSame(int oldItemPosition, int newItemPosition) {
                return mItems.get(oldItemPosition).equals(items.get(newItemPosition));
            }

            @Override
            public boolean areContentsTheSame(int oldItemPosition, int newItemPosition) {
                return mItems.get(oldItemPosition).equals(items.get(newItemPosition));
            }
        });

        mItems = items;
        diffResult.dispatchUpdatesTo(this);
    }

    static class ViewHolder<T> extends RecyclerView.ViewHolder {
        private final RecyclerViewRow<T> mRow;

        ViewHolder(RecyclerViewRow<T> itemView) {
            super((View) itemView);
            mRow = itemView;
        }
    }

    public interface RecyclerViewRow<T> {
        void setData(T item);
    }

    public interface ItemListener<T> {
        void onItemClick(T item);
    }
}
