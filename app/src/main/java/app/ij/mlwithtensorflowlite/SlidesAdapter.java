package app.ij.mlwithtensorflowlite;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

public class SlidesAdapter extends RecyclerView.Adapter<SlidesAdapter.Holder> {
    private final Context ctx; private final List<Integer> slides;
    public SlidesAdapter(Context ctx, List<Integer> slides) { this.ctx = ctx; this.slides = slides; }

    @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup p, int v) {
        View view = LayoutInflater.from(ctx).inflate(R.layout.item_slide, p, false);
        return new Holder(view);
    }
    @Override public void onBindViewHolder(@NonNull Holder h, int pos) { h.img.setImageResource(slides.get(pos)); }
    @Override public int getItemCount() { return slides.size(); }

    static class Holder extends RecyclerView.ViewHolder {
        ImageView img; Holder(@NonNull View v){ super(v); img = v.findViewById(R.id.slideImage); }
    }
}
