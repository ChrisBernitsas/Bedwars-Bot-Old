#!/usr/bin/env python3
"""Simple behavior-cloning baseline over processed Bedwars Bot datasets."""

import argparse
from dataclasses import dataclass
from pathlib import Path
from typing import List

import numpy as np
import pandas as pd
import torch
from torch import nn
from torch.utils.data import DataLoader, Dataset, random_split

FEATURE_COLUMNS = [
    "pos_x", "pos_y", "pos_z",
    "vel_x", "vel_y", "vel_z",
    "yaw", "pitch", "yaw_delta", "pitch_delta",
    "iron", "gold", "diamond", "emerald",
    "on_ground", "sprinting", "sneaking",
]

LABEL_COLUMNS = [
    "key_W", "key_A", "key_S", "key_D",
    "key_Space", "key_Shift", "key_Sprint",
    "mouse_left", "mouse_right"
]


@dataclass
class BCConfig:
    data_dir: Path
    batch_size: int = 256
    num_epochs: int = 5
    learning_rate: float = 1e-3
    train_fraction: float = 0.9
    device: str = "cuda" if torch.cuda.is_available() else "cpu"


class TickDataset(Dataset):
    def __init__(self, dataframe: pd.DataFrame):
        df = dataframe.fillna(0.0)
        self.features = torch.tensor(df[FEATURE_COLUMNS].astype(np.float32).values)
        self.labels = torch.tensor(df[LABEL_COLUMNS].astype(np.float32).values)

    def __len__(self) -> int:
        return self.features.size(0)

    def __getitem__(self, idx: int):
        return self.features[idx], self.labels[idx]


class SimpleMLP(nn.Module):
    def __init__(self, input_dim: int, output_dim: int):
        super().__init__()
        self.net = nn.Sequential(
            nn.Linear(input_dim, 128),
            nn.ReLU(),
            nn.Linear(128, 128),
            nn.ReLU(),
            nn.Linear(128, output_dim),
        )

    def forward(self, x):
        return self.net(x)


def load_dataframe(data_dir: Path) -> pd.DataFrame:
    csv_files = sorted(data_dir.glob("*.csv"))
    if not csv_files:
        raise FileNotFoundError(f"No CSV files found in {data_dir}")
    frames: List[pd.DataFrame] = []
    for csv in csv_files:
        df = pd.read_csv(csv)
        frames.append(df)
    combined = pd.concat(frames, ignore_index=True)
    return combined


def train(config: BCConfig) -> None:
    df = load_dataframe(config.data_dir)

    dataset = TickDataset(df)
    train_size = int(len(dataset) * config.train_fraction)
    val_size = len(dataset) - train_size
    train_dataset, val_dataset = random_split(dataset, [train_size, val_size])

    train_loader = DataLoader(train_dataset, batch_size=config.batch_size, shuffle=True)
    val_loader = DataLoader(val_dataset, batch_size=config.batch_size)

    model = SimpleMLP(len(FEATURE_COLUMNS), len(LABEL_COLUMNS)).to(config.device)
    criterion = nn.BCEWithLogitsLoss()
    optimizer = torch.optim.Adam(model.parameters(), lr=config.learning_rate)

    for epoch in range(1, config.num_epochs + 1):
        model.train()
        train_loss = 0.0
        for features, labels in train_loader:
            features = features.to(config.device)
            labels = labels.to(config.device)

            optimizer.zero_grad()
            logits = model(features)
            loss = criterion(logits, labels)
            loss.backward()
            optimizer.step()
            train_loss += loss.item() * features.size(0)

        train_loss /= len(train_dataset)

        model.eval()
        val_loss = 0.0
        with torch.no_grad():
            for features, labels in val_loader:
                features = features.to(config.device)
                labels = labels.to(config.device)
                logits = model(features)
                loss = criterion(logits, labels)
                val_loss += loss.item() * features.size(0)
        val_loss /= len(val_dataset)

        print(f"Epoch {epoch}: train_loss={train_loss:.4f} val_loss={val_loss:.4f}")

    output_path = Path("models") / "bc_baseline.pt"
    output_path.parent.mkdir(parents=True, exist_ok=True)
    torch.save({
        "model_state": model.state_dict(),
        "feature_columns": FEATURE_COLUMNS,
        "label_columns": LABEL_COLUMNS,
        "config": config.__dict__,
    }, output_path)
    print(f"Saved model checkpoint to {output_path.resolve()}")


def parse_args() -> BCConfig:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--data", type=Path, default=Path("data/processed"), help="Directory with processed CSV files")
    parser.add_argument("--batch-size", type=int, default=256)
    parser.add_argument("--epochs", type=int, default=5)
    parser.add_argument("--lr", type=float, default=1e-3)
    parser.add_argument("--train-frac", type=float, default=0.9)
    args = parser.parse_args()
    return BCConfig(
        data_dir=args.data,
        batch_size=args.batch_size,
        num_epochs=args.epochs,
        learning_rate=args.lr,
        train_fraction=args.train_frac,
    )


def main() -> None:
    config = parse_args()
    train(config)


if __name__ == "__main__":
    main()
